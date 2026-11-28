// JNI implementation for MNN-LLM (LLM + Embedding).
// This bridges Kotlin `MnnNative` / `MnnEmbeddingNative` to MNN::Transformer::Llm / Embedding.
// 应用只加载 OpenCL / CPU 后端；本文件不再持有任何 NPU（QNN / NeuroPilot）开关或探测。
//
// logits / attention：随仓库的 `third_party/mnn/transformers/llm/engine/src/llm.cpp` 中
// `Llm::gen_attention_mask` 在 int / mix 路径使用 `kv_seq_len = mContext->all_seq_len + seq_len`
//（约 L1358+），与上游对 decode 阶段 mask 长度的修复一致（例如 alibaba/MNN#3403）；当前 vendor 树基于 MNN 3.5.0。
#include <jni.h>
#include <android/log.h>

#include <string>
#include <mutex>
#include <memory>
#include <sstream>
#include <filesystem>
#include <algorithm>
#include <atomic>
#include <unordered_map>
#include <vector>
#include <unistd.h>
#include <fcntl.h>
#include <sched.h>
#include <dlfcn.h>
#include <sys/resource.h>
#include <cerrno>
#include <chrono>
#include <thread>
#include <fstream>
#include <cstdio>
#include <cstring>
#include <cstdint>
#include <cstdlib>
#include <cmath>
#include <iomanip>
#include <limits>
#include <queue>
#include <utility>
#include <map>
#include <functional>

#include "MNN/Interpreter.hpp"
#include "MNN/MNNForwardType.h"
#include "MNN/Tensor.hpp"
#include "MNN/HalideRuntime.h"
#include "MNN/expr/Executor.hpp"
#include "MNN/expr/ExecutorScope.hpp"
#include "MNN/expr/Module.hpp"
#include "MNN/expr/NeuralNetWorkOp.hpp"
#include "llm/llm.hpp"
#include "tokenizer/tokenizer.hpp"
// #include "zhg2p.hpp"  // TTS G2P — disabled
#include "llm/reranker.hpp"
#include "kvmeta.hpp"
// TTS disabled — client does not use MNN TTS
// #include "supertonic/mnn_supertonic_tts_impl.hpp"

// Fix 24: Trim trailing incomplete UTF-8 multi-byte sequences and replace embedded
// null bytes with '?' so the string is safe for JNI NewStringUTF (Modified UTF-8).
static std::string sanitizeForJniUtf8(const std::string& s) {
    if (s.empty()) return s;
    std::string out;
    out.reserve(s.size());
    for (size_t i = 0; i < s.size(); ) {
        auto c = static_cast<unsigned char>(s[i]);
        if (c == 0x00) {
            out += '?';
            ++i;
            continue;
        }
        size_t expectedLen;
        if ((c & 0x80) == 0)        expectedLen = 1;
        else if ((c & 0xE0) == 0xC0) expectedLen = 2;
        else if ((c & 0xF0) == 0xE0) expectedLen = 3;
        else if ((c & 0xF8) == 0xF0) expectedLen = 4;
        else { out += '?'; ++i; continue; }
        if (i + expectedLen > s.size()) break;
        bool valid = true;
        for (size_t j = 1; j < expectedLen; ++j) {
            if ((static_cast<unsigned char>(s[i + j]) & 0xC0) != 0x80) { valid = false; break; }
        }
        if (valid) {
            out.append(s, i, expectedLen);
            i += expectedLen;
        } else {
            out += '?';
            ++i;
        }
    }
    return out;
}

/**
 * 将 pending 拆成「完整 UTF-8 码点前缀」与「尾部不完整多字节序列」。
 * 流式 sync 单次 flush 的片段可能截断 emoji（4 字节），若直接 sanitize 会丢尾字节并在下一段产生多余「?」。
 */
static void splitUtf8CompletePrefix(const std::string& pending, std::string& outComplete, std::string& outRemainder) {
    outComplete.clear();
    outRemainder.clear();
    if (pending.empty()) return;
    size_t i = 0;
    while (i < pending.size()) {
        const auto c = static_cast<unsigned char>(pending[i]);
        size_t len = 0;
        if ((c & 0x80) == 0) {
            len = 1;
        } else if ((c & 0xE0) == 0xC0) {
            len = 2;
        } else if ((c & 0xF0) == 0xE0) {
            len = 3;
        } else if ((c & 0xF8) == 0xF0) {
            len = 4;
        } else {
            outComplete = pending.substr(0, i);
            outRemainder = pending.substr(i);
            return;
        }
        if (i + len > pending.size()) {
            outComplete = pending.substr(0, i);
            outRemainder = pending.substr(i);
            return;
        }
        bool valid = true;
        for (size_t j = 1; j < len; ++j) {
            if ((static_cast<unsigned char>(pending[i + j]) & 0xC0) != 0x80) {
                valid = false;
                break;
            }
        }
        if (!valid) {
            outComplete = pending.substr(0, i);
            outRemainder = pending.substr(i);
            return;
        }
        i += len;
    }
    outComplete = pending;
}

#define LOG_TAG "lightspot_mnn_jni"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::mutex g_llm_mutex;
std::mutex g_emb_mutex;
std::mutex g_rerank_mutex;

std::shared_ptr<MNN::Transformer::Llm> g_llm;
MNN::Transformer::Llm* g_active_llm = nullptr; // raw ptr to LLM currently generating; protected by g_llm_mutex
std::unique_ptr<MNN::Transformer::Embedding> g_embedding;
std::unique_ptr<MNN::Transformer::RerankerBase> g_reranker;

bool g_use_hexagon = false;   // backend_type="hexagon"
bool g_use_opencl = false;     // backend_type="opencl"
std::string g_loaded_backend_type;  // actual backend after load; used by initMnnNative to avoid overwriting config
// Fix 36: 硬编码 1.2.1 最优默认值，移除对应 setter。
bool g_use_cached_mmap = true;
// Fix 37 A5: 默认关闭 lookahead（4B+JSON 场景显著降速），由 Kotlin DataStore 开关控制。
bool g_lookahead_enabled = false;
/**
 * LLM CPU 线程数：取「最低频簇的核数」，使该簇忙碌率能顶过 core_ctl 的大核唤醒阈值。
 *
 * 背景（PMA120 / SM8850，6×3.63GHz + 2×4.61GHz）：大核簇由 core_ctl 按小核簇忙碌率
 * 动态上下线，busy_up_thres=60、min_cpus=0，即小核簇忙碌率持续低于 60% 时两个超大核
 * 会被完全关掉。实测用纯忙循环逐档加压：
 *   2 线程 → active_cpus=0，cpu6/7 恒 883MHz（idle 最低档）
 *   4 线程 → active_cpus=0，cpu6/7 恒 883MHz  ← 原硬编码值，大核全程不参与计算
 *   6 线程 → active_cpus=2，cpu6/7 升到 3129~3648MHz
 * 对应到推理：4 线程时 decode 只能跑在 6 个小核上，per-token 从 76ms 劣化到 435ms
 * （busy_ratio 4.1 → 1.35），且慢下来后等待空隙变多、忙碌率更低，会锁死在慢态出不来。
 *
 * 取小簇核数而非直接取总核数：填满小簇即可触发唤醒，唤醒后线程自然被 EAS 迁到大核，
 * 无需在唤醒前就过订阅。单簇 SoC 没有大核可唤醒，回落到历史默认值 4。
 */
static int probeLlmThreadNumber() {
    long freqs[32];
    int n = 0;
    for (int i = 0; i < 32; ++i) {
        char path[128];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i);
        FILE* f = fopen(path, "r");
        if (f == nullptr) {
            continue;
        }
        long freq = 0;
        const int got = fscanf(f, "%ld", &freq);
        fclose(f);
        if (got == 1 && freq > 0) {
            freqs[n++] = freq;
        }
    }
    if (n < 2) {
        return 4;
    }
    long lo = freqs[0];
    long hi = freqs[0];
    for (int i = 1; i < n; ++i) {
        if (freqs[i] < lo) lo = freqs[i];
        if (freqs[i] > hi) hi = freqs[i];
    }
    if (lo == hi) {
        // 全同频：无大核簇需要唤醒，维持历史默认值。
        return 4;
    }
    int lowCount = 0;
    for (int i = 0; i < n; ++i) {
        if (freqs[i] == lo) ++lowCount;
    }
    // 下限 4 保证不低于历史行为；上限 8 避免多簇服务器级 SoC 上开出过多线程。
    if (lowCount < 4) lowCount = 4;
    if (lowCount > 8) lowCount = 8;
    __android_log_print(ANDROID_LOG_INFO, "lightspot_mnn_jni",
                        "CpuTopology: cores=%d low_cluster=%ldkHz x%d high=%ldkHz -> thread_num=%d",
                        n, lo, lowCount, hi, lowCount);
    return lowCount;
}

int g_thread_num = probeLlmThreadNumber();
// Embedding 专用 CPU 计算限制（与 LLM 的 g_thread_num/g_power_mode 解耦）：
// 由 Kotlin 侧 PreVecExecutionProfile 经 setEmbeddingComputeProfileNative 写入：
//   - CONCESSION（前台低占用，「前台继续预向量化」开关开启时）：1 线程 + power=low + nice=19 + 绑非超大核；
//   - FULL（后台/锁屏全速）：4 线程 + power=normal + nice=0，不限核。
// thread_num/power 为加载期 run-config（档位切换由 Kotlin 在 chunk 边界 unload+reload 生效）；
// nice 与 affinity 由 encodeBatchNative 入口每批施加（RAII 恢复）。
int g_embedding_thread_num = 2;
std::string g_embedding_power = "low";
// encodeBatch（批量预向量化）计算线程的 nice 值；越大越让路。
int g_embedding_batch_nice = 10;
// encodeBatch 计算线程 CPU 亲和性掩码（bit i = 允许 cpu i）；0 = 不约束。
// 由 Kotlin CpuTopology 计算「排除最高频超大核簇」后写入；sched_setaffinity 失败(EPERM 等)降级为仅 nice。
std::atomic<long long> g_embedding_affinity_mask{0};
int g_draft_predict_length = 4; // 2-8, set via setDraftPredictLengthNative (per-task from Kotlin)
// MNN power mode — "high"(short tasks), "normal"(long tasks), "low"(background batch)；加载期 run-config。
std::string g_power_mode = "normal";

std::atomic<bool> g_cancel_generation{false}; // set by requestCancelGenerationNative, checked in generate loop
// Kotlin：收藏 JSON / 主题逐行分类前 setStructuredJsonDecode(true)；翻译前 setTranslationGreedyDecode(true)。
// mixed 采样链易放大长尾 logits→多语言乱码；单次生成内临时切 greedy，析构前恢复 mixed。
std::atomic<bool> g_structured_json_decode{false};
std::atomic<bool> g_translation_greedy{false};
std::atomic<bool> g_freeform_summary_greedy{false};
/** >0：下一次主 generate 在 MNN Llm::sample 内对 logits 做收件箱分流 JSON 数组约束（仅该任务由 Kotlin 设置）。 */
std::atomic<int> g_inbox_triage_expected_buckets{0};
std::string g_last_context_json; // C1: last LlmContext as JSON after generate
std::atomic<bool> g_last_generation_was_garbage{false}; // set when GarbageGuardStreambuf aborts; cleared at generate start

std::string g_last_backend = "cpu"; // "mnn_cpu" / "mnn_opencl"
std::string g_embedding_backend;     // backend of g_embedding when loaded（供 Kotlin 争用档位判定）
std::string g_tmp_path;
/** CPU 主模型外置权重路径；二次 generate 前 fadvise，减轻 mmap 页被回收后 decode 逐 token 缺页。 */
static std::string g_cpu_weight_path;
// Fix 38 A7: 实际使用的生成策略（draftmodel / eagle / lookahead / 空=Main），供 Kotlin 上报 pipeline。
std::string g_last_speculative_type;
// 3.1: 启动时一次输出 CPU SME 能力（ARMv8.2 SME 指令加速确认）
static void logCpuSmeIfNeeded() {
    static std::once_flag once;
    std::call_once(once, []() {
#ifdef __ANDROID__
        std::ifstream f("/proc/cpuinfo");
        std::string line, features;
        while (f && std::getline(f, line)) {
            if (line.size() > 9 && (line.compare(0, 9, "Features\t") == 0 || line.compare(0, 10, "Features :") == 0)) {
                features = line.substr(line[9] == '\t' ? 9 : 10);
                break;
            }
        }
        bool has_sme = !features.empty() && (features.find("sme ") != std::string::npos || features.find(" sme") != std::string::npos);
        LOGI("CPU SME check: features=%s sme_support=%d (ARMv8.2 SME, MNN_SME2=ON at build)", features.c_str(), (int)has_sme);
#else
        LOGI("CPU SME check: non-Android, skipped");
#endif
    });
}

// Fix 38 B2: available memory in MB (from /proc/meminfo on Android).
static long getMemAvailableMb() {
#ifdef __ANDROID__
    std::ifstream f("/proc/meminfo");
    if (!f) return 4096;
    std::string line;
    while (std::getline(f, line)) {
        if (line.compare(0, 13, "MemAvailable:") == 0) {
            long kb = 0;
            if (sscanf(line.c_str(), "MemAvailable: %ld kB", &kb) == 1) {
                return kb / 1024;
            }
            break;
        }
    }
    return 4096;
#else
    return 4096;
#endif
}

// Fix 38 B1: RAII guard to clear g_active_llm and restore thread priority on any exit path.
struct ActiveLlmGuard {
    std::mutex& mu;
    pid_t tid;
    int origNice;
    ~ActiveLlmGuard() {
        setpriority(PRIO_PROCESS, tid, origNice);
        std::lock_guard<std::mutex> lock(mu);
        g_active_llm = nullptr;
        g_cancel_generation.store(false);
    }
};

static inline std::string jstringToString(JNIEnv* env, jstring js) {
    if (js == nullptr) return {};
    const char* c = env->GetStringUTFChars(js, nullptr);
    std::string s = c ? c : "";
    env->ReleaseStringUTFChars(js, c);
    return s;
}

static inline std::string jsonEscape(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (char ch : s) {
        switch (ch) {
            case '\\': out += "\\\\"; break;
            case '"': out += "\\\""; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default: out += ch; break;
        }
    }
    return out;
}

static inline bool endsWith(const std::string& s, const std::string& suffix) {
    return s.size() >= suffix.size() && s.compare(s.size() - suffix.size(), suffix.size(), suffix) == 0;
}

static std::string inferConfigPath(const std::string& modelPath) {
    namespace fs = std::filesystem;
    if (modelPath.empty()) return {};

    fs::path p(modelPath);
    // If it's a JSON config path, use it directly.
    if (endsWith(modelPath, ".json")) {
        return p.string();
    }
    // If it's a directory, assume config.json inside.
    if (fs::is_directory(p)) {
        return (p / "config.json").string();
    }
    // If it's a file (e.g. llm.mnn), assume sibling config.json.
    if (p.has_parent_path()) {
        return (p.parent_path() / "config.json").string();
    }
    return "config.json";
}

static std::string inferLlmMnnPath(const std::string& anyPath) {
    namespace fs = std::filesystem;
    if (anyPath.empty()) return {};
    fs::path p(anyPath);
    if (fs::is_directory(p)) {
        return (p / "llm.mnn").string();
    }
    if (endsWith(anyPath, ".mnn")) return anyPath;
    if (endsWith(anyPath, ".json")) {
        return (p.parent_path() / "llm.mnn").string();
    }
    // fallback: treat as file, take parent
    return (p.parent_path() / "llm.mnn").string();
}

// 返回可用于动态形状检测的 .mnn 文件路径（优先 llm.mnn，其次 embedding.mnn）
static std::string inferMnnFileForDynamicShapeCheck(const std::string& anyPath) {
    namespace fs = std::filesystem;
    if (anyPath.empty()) return {};
    fs::path baseDir;
    if (fs::is_directory(fs::path(anyPath))) {
        baseDir = fs::path(anyPath);
    } else if (endsWith(anyPath, ".mnn")) {
        return anyPath;
    } else {
        baseDir = fs::path(anyPath).parent_path();
    }
    std::string llmPath = (baseDir / "llm.mnn").string();
    if (fs::exists(llmPath)) return llmPath;
    std::string embPath = (baseDir / "embedding.mnn").string();
    if (fs::exists(embPath)) return embPath;
    return llmPath; // 默认返回 llm.mnn 路径，由调用方处理不存在情况
}

static std::string relPathFromBaseDir(const std::string& baseDir, const std::string& absTarget) {
    namespace fs = std::filesystem;
    try {
        fs::path base(baseDir);
        fs::path target(absTarget);
        auto rel = fs::relative(target, base);
        return rel.string();
    } catch (...) {
        // fallback: use original (may not work if MNN prepends base_dir)
        return absTarget;
    }
}

static long getAvailMemMb() {
    std::ifstream meminfo("/proc/meminfo");
    std::string line;
    while (std::getline(meminfo, line)) {
        if (line.rfind("MemAvailable:", 0) == 0) {
            long kb = 0;
            if (sscanf(line.c_str(), "MemAvailable: %ld kB", &kb) == 1) return kb / 1024;
        }
    }
    return -1;
}

// 由 Kotlin 路由层设置（互斥），此处仅读取
static std::string chooseBackendTypeString() {
    if (g_use_hexagon) return "hexagon";
    if (g_use_opencl) return "opencl";
    return "cpu";
}

static std::string backendLabelForConfigBackend(const std::string& backendType) {
    if (backendType == "hexagon") return "mnn_hexagon";
    if (backendType == "opencl") return "mnn_opencl";
    return "mnn_cpu";
}

// 模型规模探测：读模型目录旁的元数据与外置权重体量。
//
// 部署后目录名为 `model_<timestamp>`（OnDeviceLlmManager.deployFromZipUri 覆盖了原始名），
// 路径里已不含 "4B" 等规模字样，故不能再靠路径字符串判断规模。
struct ModelScaleInfo {
    long long llmWeightBytes = 0;    // LLM 本体外置权重（config.json 的 llm_weight）
    long long totalWeightBytes = 0;  // 含视觉塔等全部 *.weight，用于内存压力判断
    int hiddenSize = 0;              // llm_config.json 的 hidden_size
    bool probed = false;
};

// 从 JSON 文本里取整数字段。仅用于读取 MNN 导出的模型元数据（扁平结构、无嵌套同名键）。
static bool readJsonIntField(const std::string& json, const std::string& key, long long& out) {
    const std::string needle = "\"" + key + "\"";
    auto pos = json.find(needle);
    if (pos == std::string::npos) return false;
    pos = json.find(':', pos + needle.size());
    if (pos == std::string::npos) return false;
    ++pos;
    while (pos < json.size() && (json[pos] == ' ' || json[pos] == '\t' || json[pos] == '\n' || json[pos] == '\r')) ++pos;
    bool neg = false;
    if (pos < json.size() && (json[pos] == '-' || json[pos] == '+')) {
        neg = (json[pos] == '-');
        ++pos;
    }
    if (pos >= json.size() || json[pos] < '0' || json[pos] > '9') return false;
    long long v = 0;
    while (pos < json.size() && json[pos] >= '0' && json[pos] <= '9') {
        v = v * 10 + (json[pos] - '0');
        ++pos;
    }
    out = neg ? -v : v;
    return true;
}

// 从 JSON 文本里取字符串字段。
static bool readJsonStringField(const std::string& json, const std::string& key, std::string& out) {
    const std::string needle = "\"" + key + "\"";
    auto pos = json.find(needle);
    if (pos == std::string::npos) return false;
    pos = json.find(':', pos + needle.size());
    if (pos == std::string::npos) return false;
    pos = json.find('"', pos + 1);
    if (pos == std::string::npos) return false;
    auto end = json.find('"', pos + 1);
    if (end == std::string::npos) return false;
    out = json.substr(pos + 1, end - pos - 1);
    return true;
}

static std::string readWholeFile(const std::filesystem::path& p) {
    std::ifstream f(p, std::ios::binary);
    if (!f) return {};
    std::ostringstream ss;
    ss << f.rdbuf();
    return ss.str();
}

static ModelScaleInfo probeModelScale(const std::string& modelPath) {
    ModelScaleInfo info;
    if (modelPath.empty()) return info;
    std::error_code ec;
    std::filesystem::path modelFile(modelPath);
    auto dir = modelFile.parent_path();
    if (dir.empty() || !std::filesystem::is_directory(dir, ec)) return info;

    // llm_config.json：hidden_size 反映模型宽度（Qwen 系列 0.6B=1024 / 1.7B=2048 / 4B=2560 / 8B=4096）
    const std::string llmCfg = readWholeFile(dir / "llm_config.json");
    if (!llmCfg.empty()) {
        long long hidden = 0;
        if (readJsonIntField(llmCfg, "hidden_size", hidden) && hidden > 0 && hidden < (1 << 20)) {
            info.hiddenSize = (int)hidden;
        }
    }

    // config.json 的 llm_weight 指向 LLM 本体外置权重文件
    const std::string cfg = readWholeFile(dir / "config.json");
    if (!cfg.empty()) {
        std::string weightName;
        if (readJsonStringField(cfg, "llm_weight", weightName) && !weightName.empty()) {
            auto sz = std::filesystem::file_size(dir / weightName, ec);
            if (!ec) info.llmWeightBytes = (long long)sz;
        }
    }

    // 总权重体量：视觉塔等同样常驻，决定实际内存压力
    for (const auto& entry : std::filesystem::directory_iterator(dir, ec)) {
        if (ec) break;
        if (!entry.is_regular_file(ec)) continue;
        if (entry.path().extension() != ".weight") continue;
        auto sz = std::filesystem::file_size(entry.path(), ec);
        if (!ec) info.totalWeightBytes += (long long)sz;
    }
    if (info.llmWeightBytes == 0 && info.totalWeightBytes > 0) {
        info.llmWeightBytes = info.totalWeightBytes;
    }
    info.probed = (info.hiddenSize > 0 || info.totalWeightBytes > 0);
    return info;
}

static std::string resolveLlmWeightPath(const std::string& modelPath) {
    if (modelPath.empty()) return {};
    std::error_code ec;
    std::filesystem::path modelFile(modelPath);
    auto dir = modelFile.parent_path();
    if (dir.empty() || !std::filesystem::is_directory(dir, ec)) return {};
    const std::string cfg = readWholeFile(dir / "config.json");
    std::string weightName;
    if (readJsonStringField(cfg, "llm_weight", weightName) && !weightName.empty()) {
        auto p = dir / weightName;
        if (std::filesystem::exists(p, ec)) return p.string();
    }
    auto fallback = dir / "llm.mnn.weight";
    if (std::filesystem::exists(fallback, ec)) return fallback.string();
    return {};
}

/** 仅 fadvise 提示。禁止再对权重做整文件触页：会挤掉 MNN 工作集，第一次 decode 从 ~14 tok/s 掉到 ~4。 */
static void prefetchCpuWeightPages(const char* reason) {
    // generate 在放开 g_llm_mutex 后调用这里，unload 同时会 clear 这条 string。先在锁内拷一份再 open。
    std::string path;
    {
        std::lock_guard<std::mutex> lock(g_llm_mutex);
        if (g_last_backend != "mnn_cpu" || g_cpu_weight_path.empty()) return;
        path = g_cpu_weight_path;
    }
    const int fd = open(path.c_str(), O_RDONLY);
    if (fd < 0) {
        LOGW("prefetchCpuWeight: open failed errno=%d path=%s", errno, path.c_str());
        return;
    }
    const off_t sz = lseek(fd, 0, SEEK_END);
    int rc = -1;
    if (sz > 0) {
        rc = posix_fadvise(fd, 0, sz, POSIX_FADV_WILLNEED);
    }
    close(fd);
    LOGI("prefetchCpuWeight: reason=%s bytes=%lld fadvise=%d", reason, (long long)sz, rc);
}

// ≥2B 判定：hidden_size ≥ 2048，或 4bit 权重 ≥ 1.2GB（2B@4bit 约 1.0–1.3GB）
static constexpr long long kLargeModelWeightBytes = 1200LL * 1024 * 1024;
static bool isLargeScaleModel(const ModelScaleInfo& info) {
    if (info.hiddenSize >= 2048) return true;
    return info.llmWeightBytes >= kLargeModelWeightBytes;
}

// TQ4 KV Cache quantization: CPU >=2B → 14, <2B → 8; GPU 固定 8（TQ3/TQ4 仅 CPU 后端实现；GPU 文档仅支持 0/8/16）
static int inferAttentionMode(const ModelScaleInfo& info, const std::string& backendType) {
    // OpenCL：勿传 14（GPU 不识别 TQ4 KV 模式，行为未定义）
    if (backendType == "opencl") return 8;
    if (info.probed) {
        // CPU 2B and above: enable TQ4（FlashAttention + KV-TQ4 = 14）
        return isLargeScaleModel(info) ? 14 : 8;
    }
    // 元数据缺失（如 Reranker 等无独立目录的路径）时保守不量化 KV
    return 8;
}

// CPU 后端 use_mmap 阈值：外置权重超过此体量时改走 file-backed 映射。
//
// 权重走匿名内存时会被 ZRAM 压缩换出，decode 每 token 遍历全部权重 → 反复解压，
// 实测 2.63GB 模型有效带宽仅约 8.9GB/s。mmap 页为干净页，可直接丢弃后从文件重读。
// 小模型仍保持 use_mmap=false（对齐 MNN Chat），避免额外映射开销。
static constexpr long long kCpuMmapWeightThresholdBytes = 1536LL * 1024 * 1024;
static bool shouldUseMmapForCpu(const ModelScaleInfo& info) {
    return info.probed && info.totalWeightBytes >= kCpuMmapWeightThresholdBytes;
}


static std::string buildRunConfigJson(
    const std::string& backendType,
    int threadNum,
    const std::string& tmpPath,
    bool useCachedMmap = true,
    bool lookaheadEnabled = false,
    bool useEagle = false,
    const std::string& eagleBaseRel = {},
    int eagleDepth = 0,
    int eagleTopK = 0,
    bool useDraftModel = false,
    const std::string& draftModelConfigPath = {},
    const std::string& modelPath = {},
    // 非空时覆盖 g_power_mode：供 Embedding 走 "low"（绑小核），与 LLM 的功耗模式解耦。
    const std::string& powerOverride = {}
) {
    const bool isGpu = (backendType == "opencl");
    const bool isHexagon = (backendType == "hexagon");
    const bool isCpu = (backendType == "cpu");
    const ModelScaleInfo modelScale = probeModelScale(modelPath);
    int attentionMode = inferAttentionMode(modelScale, backendType);
    std::ostringstream oss;
    oss << "{";
    oss << "\"backend_type\":\"" << jsonEscape(backendType) << "\"";
    oss << ",\"thread_num\":" << threadNum;
    oss << ",\"async\":true";
    oss << ",\"precision\":\"low\"";
    oss << ",\"memory\":\"low\"";
    const std::string effectivePower = powerOverride.empty() ? g_power_mode : powerOverride;
    oss << ",\"power\":\"" << jsonEscape(effectivePower) << "\"";
    // OpenCL: false/0 防 KV 残留（干净 prefill，与 llm.cpp generate_init 清 KV 语义一致）；CPU 仍 true/2
    oss << ",\"reuse_kv\":" << (isGpu ? "false" : "true");
    const int dynamicOpt = isGpu ? 0 : 2;
    oss << ",\"dynamic_option\":" << dynamicOpt;
    // sampler_type: NOT set here — model's config.json (e.g. "mixed" + penalty pipeline) is preserved
    oss << ",\"max_new_tokens\":8192";
    oss << ",\"attention_mode\":" << attentionMode;
    oss << ",\"timeout_ms\":300000";
    oss << ",\"mmap_size\":" << (isGpu ? 512 : 1024);
    oss << ",\"prompt_cache\":false";
    // prefill 分段耗时归因（见 llm.cpp PrefillProfile）：prefill_us 只有总数，无法区分
    // 分块切分、尾块补零、算子提交与实际计算等待。仅 CPU 开启，每次生成多 3~4 行日志。
    if (isCpu) {
        oss << ",\"prefill_profile\":true";
        // decode 逐 token 归因（见 generate.cpp ArGeneration::generate）：decode_us 只有总量，
        // 无法区分「整体均匀变慢」与「少数 token 因 mmap 权重页被系统回收而长时间缺页停顿」。
        // 实测同一 prompt 的 decode 会在 74.7 与 417.8 ms/token 之间跳变而同次 prefill 完全正常
        // （prefill 复用同一页 512 次，decode 每 token 流式过一遍全量权重），需 majflt 与 busy_ratio 定性。
        oss << ",\"decode_profile\":true";
        // KleidiAI（enable_kleidiai）与本工程的 mmap 权重方案互斥，故不下发：
        // use_cached_mmap=true 时 ConvolutionCommon::load 只填 canUseInt4，alpha/alphaHalf 一律不分配
        // （权重与量化参数由 mmap 直接映射，不经过 Int8Common），而 _createKleidiAIUnit 的准入条件恰好
        // 只看 canUseInt4，于是每个 int4 卷积都会进 KleidiAIConvInt8 并解引用 alpha[1] → null+4 必崩。
        // 加判空只能让它安全回退，KleidiAI kernel 一次也用不上；要真正启用须放弃 mmap，
        // 而 mmap 是为规避 2.5GB 权重被 ZRAM 反复压缩而加的，不能退。
        //
        // 同样不下发 cpu_ids（绑核）：曾把 4 线程收拢到同一簇以避免跨簇迁移，实测在 SM8850
        // （6×3.63GHz + 2×4.61GHz）上 4 线程装不进 2 核大簇，回退绑到 [0,1,2,3] 后 decode 由
        // 5.39 tok/s 掉到 2.12 tok/s（同任务同规模最差 -84%），prefill 只降 8%。decode 并行度低、
        // 对单核频率敏感，不绑核时内核本会把它调度到 4.61GHz 大核；绑核既丢了高频，又要和
        // 系统/UI 线程争抢这几个核。交回 MNN 自身的亲和性策略。
        //
        // 注意实测口径：本函数下发 "power":"high"，但 CPURuntime 侧打印为 power=0（Power_Normal），
        // 配置未透传到位。即便修好，Power_High 的算法是从最高频簇往下累加直到凑够线程数，
        // 在 SM8850 上 4 线程会把 6+2 个大核全部纳入，等价于不绑核，故不在性能路径上优先处理。
    }
    oss << ",\"chunk\":512";
    // chunk_limits：max(chunk_limits) 决定 mBlockSize（prefill 分块大小），
    // 512 避免 606-token prompt 被 pad 到 1024（浪费 ~40% 算力）。
    // DraftModel: verify batch = 1+draft_predict_length, 所有可能的 verify size 都须在 chunk_limits 内，
    // 避免 verify batch 被 pad 到 64。draft_predict_length: 2→3, 3→4, 4→5, 5→6
    // CPU 尾块按 32 粒度细化到 256，再按 64 粒度到 512：档位是懒创建的（forwardVec 只对实际
    // 遇到的长度 Module::clone），列出更多档位不增加加载耗时，warmup 仍只跑 1/64/128/256/512。
    // 实测 141-token 尾块被 pad 到 256 后白算 115 个 token（该块 7.26s，占该次 prefill 35%）。
    if (useDraftModel) {
        oss << ",\"chunk_limits\":[1,3,4,5,6,64,128,256,512]";
    } else if (isCpu) {
        oss << ",\"chunk_limits\":[1,32,64,96,128,160,192,224,256,320,384,448,512]";
    } else {
        oss << ",\"chunk_limits\":[1,64,128,256,512]";
    }
    if (isHexagon) {
        oss << ",\"max_all_tokens\":2048";
    } else if (isGpu) {
        oss << ",\"max_all_tokens\":2048";
    } else {
        oss << ",\"max_all_tokens\":4096";
    }
    
    if (!tmpPath.empty()) {
        oss << ",\"tmp_path\":\"" << jsonEscape(tmpPath) << "\"";
        // GPU 保持 use_mmap=false。大模型 CPU 才走文件映射，避开 ZRAM 反复解压。
        const bool useMmap = isCpu && shouldUseMmapForCpu(modelScale);
        oss << ",\"use_mmap\":" << (useMmap ? "true" : "false");
        // GPU KV 须留在 VRAM，CPU kvcache 也不走 mmap
        oss << ",\"kvcache_mmap\":false";
        if (backendType == "cpu" || backendType == "opencl") {
            oss << ",\"prefix_cache_path\":\"" << jsonEscape(tmpPath + "/prefixcache") << "\"";
        }
        oss << ",\"use_cached_mmap\":" << (useCachedMmap ? "true" : "false");
    }
    // Speculative decoding: DraftModel (config.json) / Lookahead.
    if (useEagle && !eagleBaseRel.empty()) {
        std::string eaglePrefix = eagleBaseRel;
        if (!eaglePrefix.empty() && eaglePrefix.back() != '/') eaglePrefix += "/";
        oss << ",\"speculative_type\":\"eagle\"";
        oss << ",\"eagle_model\":\"" << jsonEscape(eaglePrefix + "eagle.mnn") << "\"";
        oss << ",\"eagle_fc\":\"" << jsonEscape(eaglePrefix + "eagle_fc.mnn") << "\"";
        oss << ",\"eagle_d2t\":\"" << jsonEscape(eaglePrefix + "eagle_d2t.mnn") << "\"";
        if (eagleDepth > 0) {
            oss << ",\"eagle_depth\":" << eagleDepth;
        }
        if (eagleTopK > 0) {
            oss << ",\"eagle_topk\":" << eagleTopK;
        }
        oss << ",\"hidden_states\":true";
    } else if (useDraftModel && !draftModelConfigPath.empty()) {
        oss << ",\"speculative_type\":\"draftmodel\"";
        oss << ",\"draft_model\":\"" << jsonEscape(draftModelConfigPath) << "\"";
        oss << ",\"draft_predict_length\":" << g_draft_predict_length;
    } else if (lookaheadEnabled) {
        oss << ",\"speculative_type\":\"lookahead\"";
        oss << ",\"draft_predict_length\":3";
        oss << ",\"ngram_match_maxlen\":4";
        oss << ",\"ngram_update\":true";
        oss << ",\"draft_match_strictness\":\"low\"";
    } else {
        oss << ",\"speculative_type\":\"\"";
    }
    oss << "}";
    return oss.str();
}

/** MNN_USE_LOGCAT 关闭时，load() 失败原因走 printf。接到管道里再打回 logcat。 */
static std::string captureProcessStdio(const std::function<void()>& body) {
    int pipefd[2];
    if (pipe(pipefd) != 0) {
        body();
        return {};
    }
    const int savedOut = dup(STDOUT_FILENO);
    const int savedErr = dup(STDERR_FILENO);
    dup2(pipefd[1], STDOUT_FILENO);
    dup2(pipefd[1], STDERR_FILENO);
    setvbuf(stdout, nullptr, _IONBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);
    std::string captured;
    std::mutex capMu;
    std::thread drain([&]() {
        char buf[512];
        ssize_t n;
        while ((n = ::read(pipefd[0], buf, sizeof(buf))) > 0) {
            std::lock_guard<std::mutex> lock(capMu);
            if (captured.size() < 8000) {
                captured.append(buf, buf + static_cast<size_t>(n));
            }
        }
    });
    body();
    fflush(stdout);
    fflush(stderr);
    if (savedOut >= 0) dup2(savedOut, STDOUT_FILENO);
    if (savedErr >= 0) dup2(savedErr, STDERR_FILENO);
    ::close(pipefd[1]);
    drain.join();
    ::close(pipefd[0]);
    if (savedOut >= 0) ::close(savedOut);
    if (savedErr >= 0) ::close(savedErr);
    return captured;
}

static void logCapturedStdio(const std::string& traced) {
    if (traced.empty()) {
        LOGW("load stdio: (empty)");
        return;
    }
    for (size_t i = 0; i < traced.size(); i += 700) {
        const size_t n = std::min<size_t>(700, traced.size() - i);
        LOGW("load stdio: %.*s", static_cast<int>(n), traced.c_str() + i);
    }
}

static bool tryLoadWithBackend(
    MNN::Transformer::Llm* llm,
    const std::string& backendType,
    const std::string& runConfigJson
) {
    if (!llm) return false;
    bool ok = false;
    const std::string traced = captureProcessStdio([&]() {
        llm->set_config(runConfigJson);
        ok = llm->load();
    });
    if (!ok) {
        LOGW("load stdio backend=%s bytes=%zu", backendType.c_str(), traced.size());
        logCapturedStdio(traced);
    }
    return ok;
}

// Fix C: non-streaming garbage detection streambuf — aborts when ≥16 consecutive identical chars
// 权威分工（与 Kotlin 互指，改任一侧须同步）：本类 = 生成期权威，只在 token 流里掐断刷屏
// （置 g_cancel_generation / g_last_generation_was_garbage），不做业务「结果可用性」判定；
// Kotlin data/llm/translate/ContentOutputGuard.kt + data/llm/policy/OnDeviceOutputAnomalyPolicy.kt = 结果期权威
// （业务拒收 + shouldAutoClearMmap 读本类中止标志；见 prevec/NativeInferenceContentionPolicy.kt 文件头）。
class GarbageGuardStreambuf : public std::stringbuf {
public:
    const std::string& accumulated() const { return m_full; }
    bool garbageAborted() const { return m_aborted; }
protected:
    int sync() override {
        std::string s = str();
        str("");
        m_full += s;
        if (m_aborted) return 0;
        for (char c : s) {
            if (c == m_last_char) {
                if (++m_same_count >= 16) {
                    LOGW("GarbageGuardStreambuf: garbage detected (char '%c' repeated %d times), aborting", c, m_same_count);
                    g_cancel_generation.store(true);
                    if (g_active_llm) {
                        try {
                            auto* ctx = const_cast<MNN::Transformer::LlmContext*>(g_active_llm->getContext());
                            if (ctx) ctx->status = MNN::Transformer::LlmStatus::USER_CANCEL;
                        } catch (...) {}
                    }
                    m_aborted = true;
                    break;
                }
            } else {
                m_last_char = c;
                m_same_count = 1;
            }
        }
        return 0;
    }
private:
    std::string m_full;
    int m_same_count = 0;
    char m_last_char = 0;
    bool m_aborted = false;
};

/** dump_config JSON 中是否声明 has_deepstack（避免再拉一条 C++ JSON 依赖）。 */
static bool jsonConfigHasDeepstack(const std::string& json) {
    return json.find("\"has_deepstack\":true") != std::string::npos ||
           json.find("\"has_deepstack\": true") != std::string::npos;
}

/**
 * /proc/self/stat 的缺页与 CPU 时间快照，用于给一次生成做「在算 vs 在等 IO」归因。
 *
 * MNN 侧 [DecodeProf] 只覆盖 decode 循环；本快照包住整次生成，两者相减即得 prefill 段的缺页量。
 * 非 Linux 平台取不到时 valid 保持 false，调用方跳过输出。
 */
struct ProcFaultCpu {
    bool valid = false;
    unsigned long minflt = 0;
    unsigned long majflt = 0;
    unsigned long utime = 0; // clock ticks
    unsigned long stime = 0; // clock ticks
};

static ProcFaultCpu readProcFaultCpu() {
    ProcFaultCpu snap;
    FILE* f = fopen("/proc/self/stat", "r");
    if (f == nullptr) {
        return snap;
    }
    char buf[1024];
    const size_t n = fread(buf, 1, sizeof(buf) - 1, f);
    fclose(f);
    if (n == 0) {
        return snap;
    }
    buf[n] = '\0';
    // 第 2 个字段 comm 由内核用括号包裹且可能含空格，只能从最后一个 ')' 之后开始按位解析。
    const char* p = strrchr(buf, ')');
    if (p == nullptr) {
        return snap;
    }
    ++p;
    char state = 0;
    int ppid = 0, pgrp = 0, session = 0, ttyNr = 0, tpgid = 0;
    unsigned long flags = 0, minflt = 0, cminflt = 0, majflt = 0, cmajflt = 0, utime = 0, stime = 0;
    const int got = sscanf(p, " %c %d %d %d %d %d %lu %lu %lu %lu %lu %lu %lu",
                           &state, &ppid, &pgrp, &session, &ttyNr, &tpgid,
                           &flags, &minflt, &cminflt, &majflt, &cmajflt, &utime, &stime);
    if (got != 13) {
        return snap;
    }
    snap.valid = true;
    snap.minflt = minflt;
    snap.majflt = majflt;
    snap.utime = utime;
    snap.stime = stime;
    return snap;
}

static long readSysfsLong(const char* path) {
    FILE* f = fopen(path, "r");
    if (f == nullptr) {
        return -1;
    }
    long v = -1;
    const int got = fscanf(f, "%ld", &v);
    fclose(f);
    return got == 1 ? v : -1;
}

/**
 * 采样本机各核的「当前允许上限 / 硬件上限」，用于把推理变慢归因到 OEM 热控限频。
 *
 * 背景：本机（PMA120）的降频由 OPPO 私有服务 com.oplus.athena 驱动（logcat tag `Battery`
 * 的 gearVal/cpuVal），标准 Android thermal API 全程返回 0，应用侧看不见。但限频结果会
 * 直接落到 cpufreq 的 scaling_max_freq 上，且该节点在应用权限下可读（已用 run-as 验证）。
 *
 * 关键指标是 worstRatio 而非均值：线程池按份数分发、全屏障汇合，一批任务的耗时由最慢的核
 * 决定。实测热控介入后各核限频并不均匀（cpu5 限到 72%、cpu6/7 掉到 883MHz），
 * 故只有最差核的比例才与 per-token 耗时相关。
 */
struct CpuFreqCaps {
    bool valid = false;
    int cores = 0;
    double worstRatio = 1.0;   // min(scaling_max / cpuinfo_max)
    double avgRatio = 1.0;
    long worstKhz = 0;         // 最差核的当前允许上限
    long activeBig = -1;       // core_ctl 认为在线的大核数，-1 表示无此节点
};

static CpuFreqCaps readCpuFreqCaps() {
    CpuFreqCaps caps;
    double sum = 0.0;
    for (int i = 0; i < 32; ++i) {
        char path[160];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i);
        const long hw = readSysfsLong(path);
        if (hw <= 0) {
            continue;
        }
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/scaling_max_freq", i);
        const long cur = readSysfsLong(path);
        if (cur <= 0) {
            continue;
        }
        const double ratio = static_cast<double>(cur) / static_cast<double>(hw);
        if (caps.cores == 0 || ratio < caps.worstRatio) {
            caps.worstRatio = ratio;
            caps.worstKhz = cur;
        }
        sum += ratio;
        ++caps.cores;
    }
    if (caps.cores == 0) {
        return caps;
    }
    caps.valid = true;
    caps.avgRatio = sum / caps.cores;
    for (int i = 0; i < 32; ++i) {
        char path[160];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/core_ctl/active_cpus", i);
        const long v = readSysfsLong(path);
        if (v >= 0) {
            caps.activeBig = v;
            break;
        }
    }
    return caps;
}

static void logLoadModelLlmImplLine(MNN::Transformer::Llm* llm) {
    if (!llm) return;
    const std::string dumped = llm->dump_config();
    const bool hasDs = jsonConfigHasDeepstack(dumped);
    // 预编译 libMNN.so 通常不带可链接的 RTTI typeinfo，此处不能用 typeid/dynamic_cast。
    // createLLM 在 has_deepstack 时应实例化 Omni；仅 deepstack 标志即可对照线上行为。
    LOGI("loadModelNative: llm config_has_deepstack=%d (createLLM uses Omni when true)", hasDs ? 1 : 0);
}

/** loadModelNative 失败后供 Kotlin 查询：与 MnnNative.LOAD_ERR_* 一致 */
static std::atomic<int> g_last_load_model_error_code{0};

} // namespace

/** 辅助：从 vector 创建 MNN Express 常量（NCHW），供 Kokoro TTS 使用。放在 extern \"C\" 外以保证 C++ 链接。 */
template <typename T>
static MNN::Express::VARP kokoroVar(const std::vector<T>& vec, const std::vector<int>& dims) {
    return MNN::Express::_Const(vec.data(), dims, MNN::Express::NCHW, halide_type_of<T>());
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_initMnnNative(JNIEnv* env, jobject /*thiz*/, jstring cacheDir_) {
    const std::string cacheDir = jstringToString(env, cacheDir_);
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    g_tmp_path = cacheDir;
    LOGI("initMnnNative tmp_path=%s", g_tmp_path.c_str());
    // If LLM already loaded, update tmp_path (best effort). Use g_loaded_backend_type so we don't overwrite OpenCL config with CPU.
    if (g_llm) {
        const std::string backendType = g_loaded_backend_type.empty() ? chooseBackendTypeString() : g_loaded_backend_type;
        const std::string cfg = buildRunConfigJson(backendType, g_thread_num, g_tmp_path, g_use_cached_mmap, g_lookahead_enabled);
        g_llm->set_config(cfg);
    }
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setDraftPredictLengthNative(JNIEnv*, jobject, jint length) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    int v = static_cast<int>(length);
    g_draft_predict_length = (v < 2) ? 2 : ((v > 8) ? 8 : v);
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setUseHexagonNative(JNIEnv*, jobject, jboolean use) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    g_use_hexagon = (use == JNI_TRUE);
    if (g_use_hexagon) {
        g_use_opencl = false;
    }
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setUseOpenClNative(JNIEnv*, jobject, jboolean use) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    g_use_opencl = (use == JNI_TRUE);
    if (g_use_opencl) g_use_hexagon = false;
}

// Fix 37 A5: 重新暴露 lookahead 开关，默认 false，由 Kotlin DataStore 控制。
JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setLookaheadEnabledNative(JNIEnv*, jobject, jboolean use) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    g_lookahead_enabled = (use == JNI_TRUE);
}

// Fix 38 A5: Qwen3 thinking mode（按任务类型由 Kotlin 配置，当前 6 个任务均禁用）。
JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setEnableThinkingNative(JNIEnv*, jobject, jboolean enabled) {
    std::lock_guard<std::mutex> lock(g_llm_mutex);
    if (!g_llm) return;
    const char* cfg = (enabled == JNI_TRUE)
        ? "{\"jinja\":{\"context\":{\"enable_thinking\":true}}}"
        : "{\"jinja\":{\"context\":{\"enable_thinking\":false}}}";
    g_llm->set_config(cfg);
}

// 动态功率策略 — 由 Kotlin 路由层根据任务类型/长度在加载前设置
JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setPowerModeNative(JNIEnv* env, jobject, jstring mode_) {
    const std::string mode = jstringToString(env, mode_);
    if (mode == "high" || mode == "normal" || mode == "low") {
        g_power_mode = mode;
    } else {
        LOGW("setPowerModeNative: unknown mode '%s', ignoring", mode.c_str());
    }
}

/** MNN Llm::reset() 不清 prompt_len / 耗时；不归零则 pre-init 会误报成上一枪或 warmup 残留。 */
static void zeroLlmContextCounters(MNN::Transformer::Llm* llm) {
    if (!llm) return;
    auto* ctx = const_cast<MNN::Transformer::LlmContext*>(llm->getContext());
    if (!ctx) return;
    ctx->prompt_len = 0;
    ctx->prefill_us = 0;
    ctx->decode_us = 0;
    ctx->sample_us = 0;
}

/** 只清会话/KV，不卸载权重。OpenCL/CPU 同一套，避免 warmup size=1 残留。返回 wipe 前 hist。 */
static size_t wipeLlmSessionKeepWeights(MNN::Transformer::Llm* llm) {
    if (!llm) return 0;
    size_t hist = 0;
    try {
        hist = llm->getCurrentHistory();
    } catch (...) {
        hist = 0;
    }
    const auto* ctxBefore = llm->getContext();
    const int promptLenBefore = ctxBefore ? ctxBefore->prompt_len : -1;
    // hist 为 0 时 context.prompt_len 仍可能是 warmup 的 1；按 1 再抹一次。
    const size_t drop = hist > 0 ? hist : 1;
    try {
        llm->setKVCacheInfo(0, drop);
    } catch (...) {
    }
    llm->reset();
    zeroLlmContextCounters(llm);
    size_t histAfter = 0;
    try {
        histAfter = llm->getCurrentHistory();
    } catch (...) {
        histAfter = 0;
    }
    LOGI("wipeLlmSessionKeepWeights: hist=%zu drop=%zu prompt_len_before=%d hist_after=%zu",
         hist, drop, promptLenBefore, histAfter);
    return hist;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_resetLlmSessionNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_llm_mutex);
    if (!g_llm) return;
    if (g_active_llm) {
        LOGW("resetLlmSessionNative: generation active, skip");
        return;
    }
    try {
        const size_t hist = wipeLlmSessionKeepWeights(g_llm.get());
        LOGI("resetLlmSessionNative: ok backend=%s wiped=1 hist=%zu", g_last_backend.c_str(), hist);
    } catch (const std::exception& e) {
        LOGW("resetLlmSessionNative: exception: %s", e.what());
    } catch (...) {
        LOGW("resetLlmSessionNative: unknown exception");
    }
}

/** 调参结果会被加载线程写、Kotlin 查询线程读；atomic 避免撕裂读。 */
static std::atomic<int> g_last_tuning_op_encoder_number{0};

/** 与 MnnNative.LOAD_ERR_* 数值一致，供 loadModel 失败后 Kotlin 决定是否重试 */
constexpr int kLoadErrNone = 0;
constexpr int kLoadErrRefusedGenerationInProgress = 1;
constexpr int kLoadErrEmptyConfig = 2;
constexpr int kLoadErrCreateLlm = 3;
constexpr int kLoadErrBackendLoad = 4;
constexpr int kLoadErrWarmupFatal = 5;

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_loadModelNative(JNIEnv* env, jobject /*thiz*/, jstring modelPath_, jstring draftPath_, jstring mmapDir_, jint cachedOpEncoderNumber) {
    const std::string modelPath = jstringToString(env, modelPath_);
    const std::string draftPath = jstringToString(env, draftPath_);
    const std::string mmapDir = jstringToString(env, mmapDir_);
    const std::string pathForMmap = mmapDir.empty() ? g_tmp_path : mmapDir;
    const int cachedEncoder = static_cast<int>(cachedOpEncoderNumber);

    const auto loadT0 = std::chrono::steady_clock::now();
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    g_last_load_model_error_code.store(kLoadErrNone);
    if (g_active_llm) {
        LOGE("loadModelNative: refused: generation in progress");
        g_last_load_model_error_code.store(kLoadErrRefusedGenerationInProgress);
        return JNI_FALSE;
    }
    // 修复：重置 cancel 标志。上一轮 unloadModelNative / requestCancelGeneration /
    // GarbageGuardStreambuf 可能遗留 g_cancel_generation=true，若不清零：
    //   - Phase 2 warmup（128/256/512）会在首轮循环被判定为「cancelled by user」直接跳过
    //   - 随后 tuning 分支同样走 g_cancel_generation 判定，导致 OP_ENCODER_NUMBER 走默认值
    g_cancel_generation.store(false);
    if (g_llm) {
        LOGI("loadModelNative: releasing previous g_llm before new load (avoid RSS overlap with failed/partial sessions)");
        try {
            g_llm->reset();
        } catch (...) {
        }
        g_llm.reset();
        g_loaded_backend_type.clear();
        g_last_speculative_type.clear();
        g_last_backend = "cpu";
        g_cpu_weight_path.clear();
    }
    logCpuSmeIfNeeded();
    g_last_tuning_op_encoder_number = 0;
    g_last_backend = "cpu";

    const std::string configPath = inferConfigPath(modelPath);
    if (configPath.empty()) {
        LOGE("loadModelNative: empty configPath (modelPath=%s)", modelPath.c_str());
        g_last_load_model_error_code.store(kLoadErrEmptyConfig);
        return JNI_FALSE;
    }

    // Draft path: 以 config.json 识别 DraftModel，或以 eagle.mnn 识别旧版投机解码格式。
    namespace fs = std::filesystem;
    const fs::path baseDir = fs::path(configPath).parent_path();
    bool useEagle = false;
    std::string eagleBaseRel;
    int eagleDepth = 0;
    int eagleTopK = 0;
    bool useDraftModel = false;
    std::string draftModelConfigPath;
    if (!draftPath.empty()) {
        const std::string draftModelAbs = inferLlmMnnPath(draftPath);
        std::string draftDirStr;
        if (fs::is_directory(fs::path(draftPath))) {
            draftDirStr = fs::path(draftPath).string();
        } else {
            draftDirStr = fs::path(draftModelAbs).parent_path().string();
        }
        const auto eagleMnn = fs::path(draftDirStr) / "eagle.mnn";
        const auto configJson = fs::path(draftDirStr) / "config.json";
        if (fs::exists(eagleMnn)) {
            useEagle = true;
            eagleBaseRel = draftDirStr;
            LOGI("Legacy eagle.mnn directory detected: %s", draftDirStr.c_str());
        } else if (fs::exists(configJson)) {
            useDraftModel = true;
            draftModelConfigPath = configJson.string();
            LOGI("DraftModel detected: config=%s", draftModelConfigPath.c_str());
        } else {
            LOGW("loadModelNative: draft path has neither eagle.mnn nor config.json (dir=%s)", draftDirStr.c_str());
        }
    }

    // Load phase: run createLLM + set_config + load() under CPU ExecutorScope to reduce GPU memory spike (align with MNN Chat).
    MNN::BackendConfig backendConfig;
    auto executor = MNN::Express::Executor::newExecutor(MNN_FORWARD_CPU, backendConfig, 1);
    MNN::Express::ExecutorScope scope(executor);

    std::unique_ptr<MNN::Transformer::Llm> llm(MNN::Transformer::Llm::createLLM(configPath));
    if (!llm) {
        LOGE("loadModelNative: createLLM failed (configPath=%s)", configPath.c_str());
        g_last_load_model_error_code.store(kLoadErrCreateLlm);
        return JNI_FALSE;
    }

    std::string backendType = chooseBackendTypeString();

    std::string cfg = buildRunConfigJson(backendType, g_thread_num, pathForMmap, g_use_cached_mmap, g_lookahead_enabled, useEagle, eagleBaseRel, eagleDepth, eagleTopK, useDraftModel, draftModelConfigPath, modelPath);

    {
        const ModelScaleInfo scale = probeModelScale(modelPath);
        LOGI("loadModelNative: model scale probed=%d hidden_size=%d llm_weight_mb=%lld total_weight_mb=%lld → large=%d weight_mmap=%d backend=%s",
             (int)scale.probed, scale.hiddenSize,
             scale.llmWeightBytes / (1024 * 1024), scale.totalWeightBytes / (1024 * 1024),
             (int)isLargeScaleModel(scale), (int)(backendType == "cpu" && shouldUseMmapForCpu(scale)),
             backendType.c_str());
    }

    bool ok = tryLoadWithBackend(llm.get(), backendType, cfg);
    if (!ok) {
        LOGW("loadModelNative: load failed with backend_type=%s", backendType.c_str());
    }

    if (!ok) {
        LOGE("loadModelNative: load() failed (configPath=%s)", configPath.c_str());
        g_last_load_model_error_code.store(kLoadErrBackendLoad);
        return JNI_FALSE;
    }

    const bool isGpuBackend = (backendType == "opencl");
    bool draftWarmupComplete = false;

    // Plan F: two-phase warmup — essential (non-cancellable) + optional (cancellable)
    auto doWarmupSingle = [&](int warmSize) -> int {
        LOGI("loadModelNative: warmup start, size=%d, backend=%s", warmSize, backendType.c_str());
        std::string traced;
        traced = captureProcessStdio([&]() {
            llm->generate_init(nullptr, nullptr);
            std::vector<int> warmup_ids(warmSize, 0);
            llm->generate(warmup_ids, 0);
        });
        const auto* wCtx = llm->getContext();
        if (wCtx) {
            LOGI("loadModelNative: warmup post-generate status=%d, gen_seq_len=%d, prompt_len=%d, prefill_us=%lld",
                 static_cast<int>(wCtx->status), wCtx->gen_seq_len, wCtx->prompt_len, (long long)wCtx->prefill_us);
            if (wCtx->status == MNN::Transformer::LlmStatus::INTERNAL_ERROR) {
                LOGW("loadModelNative: warmup stdio backend=%s bytes=%zu", backendType.c_str(), traced.size());
                logCapturedStdio(traced);
                return -1;
            }
        }
        size_t hist = llm->getCurrentHistory();
        if (hist > 0) llm->setKVCacheInfo(0, hist);
        llm->reset();
        std::this_thread::yield();
        return 0;
    };

    // OpenCL 在部分模型上仍可能在 resize 中 SIGSEGV。siglongjmp 与 g_llm_mutex 的 lock_guard 不兼容
    // （会跳过析构），故不在 JNI 层捕获 SIGSEGV；依赖 Session::createPipelineBackend 对 onCreate==nullptr 的防护。
    try {
            // Phase 1: essential warmup (NOT cancellable) — ensures basic graph compilation
            // GPU: 仅 size=1，避免 resize 路径 SIGSEGV（OpenCL）
            const std::vector<int> essentialSizes = isGpuBackend
                ? std::vector<int>{1}
                : (useDraftModel
                    ? std::vector<int>{1, 3, 4, 5, 6, 64}
                    : std::vector<int>{1, 64});
            const long warmupMemThresholdMb = 500;
            bool skipRemainingVerifySizes = false;
            bool speculativeAbandoned = false;
            long cachedAvailMb = getAvailMemMb();

            for (int warmSize : essentialSizes) {
                if (cachedAvailMb >= 0 && cachedAvailMb < warmupMemThresholdMb) {
                    LOGW("loadModelNative: skipping remaining essential warmup (availMem=%ldMB < %ldMB)", cachedAvailMb, warmupMemThresholdMb);
                    break;
                }
                if (skipRemainingVerifySizes && warmSize >= 3 && warmSize <= 6) continue;
                if (warmSize == 64) {
                    skipRemainingVerifySizes = false;
                    if (useDraftModel && !speculativeAbandoned) draftWarmupComplete = true;
                }
                int rc = doWarmupSingle(warmSize);
                if (rc == -1) {
                    if (useDraftModel && backendType == "cpu" && warmSize >= 3 && warmSize <= 6) {
                        int adaptedDraftLength = warmSize - 2;
                        if (adaptedDraftLength >= 2) {
                            llm->setDraftLength(adaptedDraftLength);
                            g_draft_predict_length = adaptedDraftLength;
                            LOGI("loadModelNative: warmup INTERNAL_ERROR at size=%d, adaptive setDraftLength=%d", warmSize, adaptedDraftLength);
                            skipRemainingVerifySizes = true;
                            continue;
                        }
                        LOGW("loadModelNative: warmup INTERNAL_ERROR at size=%d, abandoning speculative decoding", warmSize);
                        speculativeAbandoned = true;
                        skipRemainingVerifySizes = true;
                        continue;
                    }
                    LOGE("loadModelNative: warmup INTERNAL_ERROR — backend %s is non-functional, aborting load", backendType.c_str());
                    llm->reset();
                    g_last_load_model_error_code.store(kLoadErrWarmupFatal);
                    return JNI_FALSE;
                }
            }
            LOGI("loadModelNative: essential warmup completed (phase 1)");

            // Phase 2: larger prefill sizes（CPU，可取消）。
            // GPU 跳过 Phase2（128/256/512 resize 易 SIGSEGV）。
            if (!isGpuBackend) {
            const std::vector<int> optionalSizes = {128, 256, 512};
            for (int warmSize : optionalSizes) {
                if (g_cancel_generation.load()) {
                    LOGW("loadModelNative: optional warmup cancelled by user, skipping remaining (phase 2)");
                    try { llm->reset(); } catch (...) {}
                    break;
                }
                if (cachedAvailMb >= 0 && cachedAvailMb < warmupMemThresholdMb) {
                    LOGW("loadModelNative: skipping remaining optional warmup (availMem=%ldMB)", cachedAvailMb);
                    break;
                }
                (void)doWarmupSingle(warmSize);
            }
            }

            if (!useDraftModel) {
                draftWarmupComplete = true;
            } else if (!draftWarmupComplete && !speculativeAbandoned && !g_cancel_generation.load()) {
                draftWarmupComplete = true;
            }
            if (speculativeAbandoned) {
                useDraftModel = false;
                LOGI("loadModelNative: speculative decoding abandoned due to verify failures, falling back to main-only mode");
            }
            LOGI("loadModelNative: warmup completed successfully, availMem=%ldMB", cachedAvailMb);
            try {
                const size_t hist = wipeLlmSessionKeepWeights(llm.get());
                LOGI("loadModelNative: post-warmup session wiped (weights kept) hist=%zu", hist);
            } catch (...) {
                LOGW("loadModelNative: post-warmup session wipe failed");
            }

            // OpenCL：Phase1 只有 size=1。若此处把 runtime cache 刷盘，会把完整串行档
            //（64/128/256/512）覆盖成 ~1MB；Kotlin 还原快照后再被 detach 线程冲掉，导致每次
            // generate 前都重编 2～512。GPU 完整档只允许 debugWarmupChunkSizesNative 同步 flush。
            // CPU 无 runtime cache 可刷。
            if (isGpuBackend) {
                LOGI("loadModelNative: skip runtime cache flush after size=1 warmup, backend=%s",
                     backendType.c_str());
            }
        } catch (const std::exception& e) {
            LOGW("loadModelNative: warmup failed with exception: %s", e.what());
            try { llm->reset(); } catch (...) {}
        } catch (...) {
            LOGW("loadModelNative: warmup skipped or failed (unknown exception)");
            try { llm->reset(); } catch (...) {}
        }

    constexpr int kDefaultOpEncoderNumber = 10;
    using SetOpEncoderFn = void (*)(void* llm_ptr, int value);
    using GetOpEncoderFn = int (*)(const void* llm_ptr);
    SetOpEncoderFn set_op = reinterpret_cast<SetOpEncoderFn>(dlsym(RTLD_DEFAULT, "_ZN3MNN11Transformer3Llm23setOpEncoderNumberForCommitEi"));
    GetOpEncoderFn get_op = reinterpret_cast<GetOpEncoderFn>(dlsym(RTLD_DEFAULT, "_ZN3MNN11Transformer3Llm24getOpEncoderNumberForCommitEv"));

    if (g_cancel_generation.load()) {
        if (useDraftModel && !draftWarmupComplete) {
            LOGW("loadModelNative: cancelled before verify warmup completed, disabling speculative decoding");
            useDraftModel = false;
        }
        LOGW("loadModelNative: cancelled before tuning phase, returning loaded model with default tuning");
        if (set_op) set_op(llm.get(), kDefaultOpEncoderNumber);
        g_last_tuning_op_encoder_number = 0;
    } else if (cachedEncoder > 0 && set_op) {
        set_op(llm.get(), cachedEncoder);
        g_last_tuning_op_encoder_number = cachedEncoder;
        LOGI("loadModelNative: using cached OP_ENCODER_NUMBER=%d", cachedEncoder);
    } else {
        long tuneAvailMb = getAvailMemMb();
        bool skipTuning = isGpuBackend && tuneAvailMb >= 0 && tuneAvailMb < 800;
        if (skipTuning) {
            if (set_op) set_op(llm.get(), kDefaultOpEncoderNumber);
            g_last_tuning_op_encoder_number = 0;
            LOGW("loadModelNative: GPU backend + low memory (%ldMB), skipping tuning", tuneAvailMb);
        } else {
            try {
                if (isGpuBackend) {
                    llm->tuning(MNN::Transformer::OP_ENCODER_NUMBER, {5, 10});
                } else {
                    llm->tuning(MNN::Transformer::OP_ENCODER_NUMBER, {5, 10, 20});
                }
                g_last_tuning_op_encoder_number = get_op ? get_op(llm.get()) : 0;
                if (g_last_tuning_op_encoder_number <= 0) g_last_tuning_op_encoder_number = kDefaultOpEncoderNumber;
                LOGI("loadModelNative: tuning done, OP_ENCODER_NUMBER=%d", g_last_tuning_op_encoder_number.load());
            } catch (...) {
                LOGW("loadModelNative: tuning skipped or failed");
                g_last_tuning_op_encoder_number = 0;
            }
        }
    }

    g_last_backend = backendLabelForConfigBackend(backendType);
    if (useDraftModel) {
        g_last_speculative_type = "draftmodel";
    } else if (useEagle) {
        g_last_speculative_type = "eagle";
    } else if (g_lookahead_enabled) {
        g_last_speculative_type = "lookahead";
    } else {
        g_last_speculative_type.clear();
    }
    const auto loadMs = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - loadT0).count();
    LOGI("LoadPerf: loadModelNative total_ms=%lld backend=%s", (long long)loadMs, g_last_backend.c_str());
    LOGI("loadModelNative: loaded ok, backend=%s, speculative=%s", g_last_backend.c_str(), g_last_speculative_type.empty() ? "main" : g_last_speculative_type.c_str());
    logLoadModelLlmImplLine(llm.get());
    LOGI("loadModelNative: config=%s", cfg.c_str());
    g_use_opencl = false;
    g_loaded_backend_type = backendType;
    g_llm = std::move(llm);
    g_cpu_weight_path = (g_last_backend == "mnn_cpu") ? resolveLlmWeightPath(modelPath) : std::string{};
    if (g_last_backend == "mnn_cpu" && g_cpu_weight_path.empty()) {
        LOGW("loadModelNative: CPU weight path unresolved, prefetch disabled");
    }
    g_last_load_model_error_code.store(kLoadErrNone);
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastLoadModelErrorCodeNative(JNIEnv*, jobject) {
    return g_last_load_model_error_code.load();
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_unloadModelNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    if (g_active_llm) {
        g_cancel_generation.store(true);
        auto* ctx = const_cast<MNN::Transformer::LlmContext*>(g_active_llm->getContext());
        if (ctx) ctx->status = MNN::Transformer::LlmStatus::USER_CANCEL;
    }
    g_llm.reset();
    g_active_llm = nullptr;
    g_last_backend = "cpu";
    g_cpu_weight_path.clear();
    g_loaded_backend_type.clear();
    g_last_speculative_type.clear();
    g_use_opencl = false;
}

/**
 * Debug：对已加载 Main 模型按给定 prefill 长度串行 warmup，并刷 runtime cache。
 * 每档打 wall_ms / prefill_us / MemAvailable，便于对照冷编译耗时与内存。
 * 返回简短汇总字符串；失败以 "error:…" 开头。
 */
JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_debugWarmupChunkSizesNative(JNIEnv* env, jobject, jintArray sizes_) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    if (!g_llm) {
        return env->NewStringUTF("error:not_loaded");
    }
    if (g_active_llm != nullptr) {
        return env->NewStringUTF("error:generation_busy");
    }
    if (sizes_ == nullptr) {
        return env->NewStringUTF("error:null_sizes");
    }
    const jsize n = env->GetArrayLength(sizes_);
    if (n <= 0) {
        return env->NewStringUTF("error:empty_sizes");
    }
    std::vector<jint> sizes(static_cast<size_t>(n));
    env->GetIntArrayRegion(sizes_, 0, n, sizes.data());

    g_cancel_generation.store(false);
    auto* llm = g_llm.get();
    const std::string backend = g_loaded_backend_type.empty() ? g_last_backend : g_loaded_backend_type;
    const long memStart = getAvailMemMb();
    const auto wallAll0 = std::chrono::steady_clock::now();
    LOGI("==== debugChunkWarmup BEGIN count=%d backend=%s availMemMb=%ld ====",
         (int)n, backend.c_str(), memStart);

    std::ostringstream summary;
    summary << "ok backend=" << backend << " memStartMb=" << memStart;
    int okCount = 0;
    int failCount = 0;

    for (jsize i = 0; i < n; ++i) {
        const int warmSize = static_cast<int>(sizes[static_cast<size_t>(i)]);
        if (warmSize <= 0 || warmSize > 8192) {
            LOGW("debugChunkWarmup: skip invalid size=%d", warmSize);
            summary << " skip=" << warmSize;
            continue;
        }
        if (g_cancel_generation.load()) {
            LOGW("debugChunkWarmup: cancelled before size=%d", warmSize);
            summary << " cancelled_at=" << warmSize;
            break;
        }
        const long memBefore = getAvailMemMb();
        const auto t0 = std::chrono::steady_clock::now();
        LOGI("==== debugChunkWarmup SIZE_BEGIN size=%d availMemMb=%ld backend=%s ====",
             warmSize, memBefore, backend.c_str());
        long long prefillUs = -1;
        int promptLen = -1;
        int status = -1;
        bool ok = false;
        try {
            g_active_llm = llm;
            llm->generate_init(nullptr, nullptr);
            std::vector<int> warmupIds(static_cast<size_t>(warmSize), 0);
            llm->generate(warmupIds, 0);
            const auto* wCtx = llm->getContext();
            if (wCtx) {
                status = static_cast<int>(wCtx->status);
                promptLen = wCtx->prompt_len;
                prefillUs = static_cast<long long>(wCtx->prefill_us);
                ok = (wCtx->status != MNN::Transformer::LlmStatus::INTERNAL_ERROR);
            } else {
                ok = true;
            }
            const size_t hist = llm->getCurrentHistory();
            if (hist > 0) llm->setKVCacheInfo(0, hist);
            llm->reset();
        } catch (const std::exception& e) {
            LOGE("debugChunkWarmup: size=%d exception=%s", warmSize, e.what());
            ok = false;
            try { llm->reset(); } catch (...) {}
        } catch (...) {
            LOGE("debugChunkWarmup: size=%d unknown exception", warmSize);
            ok = false;
            try { llm->reset(); } catch (...) {}
        }
        g_active_llm = nullptr;
        const auto t1 = std::chrono::steady_clock::now();
        const long long wallMs =
            std::chrono::duration_cast<std::chrono::milliseconds>(t1 - t0).count();
        const long memAfter = getAvailMemMb();
        LOGI("==== debugChunkWarmup SIZE_END size=%d ok=%d wall_ms=%lld prefill_us=%lld "
             "prompt_len=%d status=%d availMemMb_before=%ld after=%ld deltaMb=%ld ====",
             warmSize, ok ? 1 : 0, wallMs, prefillUs, promptLen, status,
             memBefore, memAfter, (memBefore >= 0 && memAfter >= 0) ? (memAfter - memBefore) : 0L);
        if (ok) {
            ++okCount;
            summary << " s" << warmSize << "=" << wallMs << "ms";
        } else {
            ++failCount;
            summary << " FAIL_s" << warmSize << "=" << wallMs << "ms";
        }
        std::this_thread::yield();
    }

    // 同步刷盘，便于立刻 ls cachefile 大小
    using UpdateCacheFn = void (*)(void*);
    auto update_cache = reinterpret_cast<UpdateCacheFn>(
        dlsym(RTLD_DEFAULT, "_ZN3MNN11Transformer3Llm18updateRuntimeCacheEv"));
    if (update_cache && llm) {
        update_cache(llm);
        LOGI("debugChunkWarmup: runtime cache flushed to disk (sync), backend=%s", backend.c_str());
        summary << " cache_flushed=1";
    } else {
        LOGW("debugChunkWarmup: updateRuntimeCache symbol missing");
        summary << " cache_flushed=0";
    }

    const long memEnd = getAvailMemMb();
    const auto wallAll1 = std::chrono::steady_clock::now();
    const long long totalMs =
        std::chrono::duration_cast<std::chrono::milliseconds>(wallAll1 - wallAll0).count();
    LOGI("==== debugChunkWarmup END ok=%d fail=%d total_ms=%lld availMemMb_end=%ld deltaFromStartMb=%ld ====",
         okCount, failCount, totalMs, memEnd,
         (memStart >= 0 && memEnd >= 0) ? (memEnd - memStart) : 0L);
    summary << " ok=" << okCount << " fail=" << failCount << " totalMs=" << totalMs
            << " memEndMb=" << memEnd;
    return env->NewStringUTF(summary.str().c_str());
}

/**
 * 设备级 OpenCL 可用性探测（不加载 LLM）：
 * dlopen libOpenCL.so → clGetPlatformIDs → clGetDeviceIDs(GPU，必要时 ALL)。
 * 返回 "ok:…" 或 "unsupported:reason"。
 */
JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_probeOpenClSupportNative(JNIEnv* env, jobject) {
    using cl_int = int32_t;
    using cl_uint = uint32_t;
    using cl_device_type = uint64_t;
    using cl_platform_id = void*;
    using cl_device_id = void*;
    constexpr cl_int kClSuccess = 0;
    constexpr cl_device_type kClDeviceTypeGpu = 1ull << 2;
    constexpr cl_device_type kClDeviceTypeAll = 0xFFFFFFFFull;

    using ClGetPlatformIDs = cl_int (*)(cl_uint, cl_platform_id*, cl_uint*);
    using ClGetDeviceIDs = cl_int (*)(cl_platform_id, cl_device_type, cl_uint, cl_device_id*, cl_uint*);

    void* handle = dlopen("libOpenCL.so", RTLD_NOW);
    if (!handle) {
        handle = dlopen("libOpenCL.so", RTLD_LAZY);
    }
    if (!handle) {
        LOGW("probeOpenClSupport: dlopen libOpenCL.so failed: %s", dlerror());
        return env->NewStringUTF("unsupported:dlopen_libOpenCL_failed");
    }
    auto getPlatforms = reinterpret_cast<ClGetPlatformIDs>(dlsym(handle, "clGetPlatformIDs"));
    auto getDevices = reinterpret_cast<ClGetDeviceIDs>(dlsym(handle, "clGetDeviceIDs"));
    if (!getPlatforms || !getDevices) {
        dlclose(handle);
        return env->NewStringUTF("unsupported:missing_clGetPlatformIDs_or_clGetDeviceIDs");
    }
    cl_uint platformCount = 0;
    cl_int st = getPlatforms(0, nullptr, &platformCount);
    if (st != kClSuccess || platformCount == 0) {
        dlclose(handle);
        LOGW("probeOpenClSupport: no platforms st=%d count=%u", (int)st, (unsigned)platformCount);
        return env->NewStringUTF("unsupported:no_opencl_platforms");
    }
    std::vector<cl_platform_id> platforms(static_cast<size_t>(platformCount));
    st = getPlatforms(platformCount, platforms.data(), nullptr);
    if (st != kClSuccess) {
        dlclose(handle);
        return env->NewStringUTF("unsupported:clGetPlatformIDs_failed");
    }
    cl_uint gpuDevices = 0;
    cl_uint allDevices = 0;
    for (cl_uint i = 0; i < platformCount; ++i) {
        cl_uint nGpu = 0;
        if (getDevices(platforms[i], kClDeviceTypeGpu, 0, nullptr, &nGpu) == kClSuccess) {
            gpuDevices += nGpu;
        }
        cl_uint nAll = 0;
        if (getDevices(platforms[i], kClDeviceTypeAll, 0, nullptr, &nAll) == kClSuccess) {
            allDevices += nAll;
        }
    }
    dlclose(handle);
    if (gpuDevices == 0 && allDevices == 0) {
        LOGW("probeOpenClSupport: platforms=%u but no devices", (unsigned)platformCount);
        return env->NewStringUTF("unsupported:no_opencl_devices");
    }
    std::ostringstream oss;
    oss << "ok:platforms=" << platformCount
        << " gpu_devices=" << gpuDevices
        << " all_devices=" << allDevices;
    LOGI("probeOpenClSupport: %s", oss.str().c_str());
    return env->NewStringUTF(oss.str().c_str());
}

/** 不建 DSP 会话：桩库能 dlopen，且本应用目录里有 skel，才算支持。 */
JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_probeHexagonSupportNative(JNIEnv* env, jobject, jstring nativeLibDir_) {
    const std::string nativeLibDir = jstringToString(env, nativeLibDir_);
    const std::string skel = nativeLibDir + "/libMNN_htpops_skel.so";
    if (access(skel.c_str(), R_OK) != 0) {
        return env->NewStringUTF("unsupported:skel_missing");
    }
    void* stub = dlopen("libMNN_htpops.so", RTLD_NOW | RTLD_LOCAL);
    if (!stub) {
        LOGW("probeHexagonSupport: dlopen libMNN_htpops.so failed: %s", dlerror());
        return env->NewStringUTF("unsupported:htpops_missing");
    }
    dlclose(stub);
    return env->NewStringUTF("ok:htpops");
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_isLoadedNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    return g_llm ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastLoadBackendNative(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    return env->NewStringUTF(g_last_backend.c_str());
}

// Fix 38 A7: 返回实际使用的生成策略（draftmodel / eagle / lookahead / 空），供 Kotlin 上报 pipeline 标签。
JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getActualPipelineNative(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> _l(g_llm_mutex);
    return env->NewStringUTF(g_last_speculative_type.c_str());
}

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastTuningOpEncoderNumberNative(JNIEnv*, jobject) {
    return static_cast<jint>(g_last_tuning_op_encoder_number.load());
}

// Fix 37 D1: try_lock 避免 UI 线程在 generateNative 持锁时阻塞导致卡死/崩溃。
JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_requestCancelGenerationNative(JNIEnv*, jobject) {
    g_cancel_generation.store(true);
    std::unique_lock<std::mutex> lock(g_llm_mutex, std::try_to_lock);
    if (lock.owns_lock() && g_active_llm) {
        auto* ctx = const_cast<MNN::Transformer::LlmContext*>(g_active_llm->getContext());
        if (ctx) ctx->status = MNN::Transformer::LlmStatus::USER_CANCEL;
    }
}

static void captureContextJson(MNN::Transformer::Llm* llm) {
    g_last_context_json.clear();
    if (!llm) return;
    const auto* ctx = llm->getContext();
    if (!ctx) return;
    std::ostringstream o;
    o << "{\"prompt_len\":" << ctx->prompt_len
      << ",\"gen_seq_len\":" << ctx->gen_seq_len
      << ",\"prefill_us\":" << ctx->prefill_us
      << ",\"decode_us\":" << ctx->decode_us
      << ",\"sample_us\":" << ctx->sample_us << "}";
    g_last_context_json = o.str();
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastContextJsonNative(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_llm_mutex);  // Fix 38 B1: thread-safe read
    return env->NewStringUTF(g_last_context_json.c_str());
}

// Fix 9a: poll g_active_llm until idle or timeout, used by Kotlin to synchronize after cancel/timeout.
JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_waitForGenerationIdleNative(JNIEnv*, jobject, jlong timeoutMs) {
    auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    while (std::chrono::steady_clock::now() < deadline) {
        {
            std::lock_guard<std::mutex> lock(g_llm_mutex);
            if (!g_active_llm) return JNI_TRUE;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(100));
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_resetCancelFlagNative(JNIEnv*, jobject) {
    g_cancel_generation.store(false);
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setStructuredJsonDecodeNative(JNIEnv*, jobject, jboolean enable) {
    g_structured_json_decode.store(enable == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setTranslationGreedyDecodeNative(JNIEnv*, jobject, jboolean enable) {
    g_translation_greedy.store(enable == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setFreeformSummaryGreedyDecodeNative(JNIEnv*, jobject, jboolean enable) {
    g_freeform_summary_greedy.store(enable == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setInboxTriageExpectedBucketsNative(JNIEnv*, jobject, jint n) {
    g_inbox_triage_expected_buckets.store(n < 0 ? 0 : static_cast<int>(n));
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_wasLastGenerationGarbageNative(JNIEnv*, jobject) {
    return g_last_generation_was_garbage.load() ? JNI_TRUE : JNI_FALSE;
}

// --- Reranker JNI（CPU 加载，MNN set_config 调优） ---

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnRerankerNative_loadModelRerankerNative(JNIEnv* env, jobject, jstring modelPath_) {
    const auto loadT0 = std::chrono::steady_clock::now();
    const std::string modelPath = jstringToString(env, modelPath_);
    std::lock_guard<std::mutex> _l(g_rerank_mutex);

    const std::string configPath = inferConfigPath(modelPath);
    if (configPath.empty()) {
        LOGE("Reranker load: empty configPath (modelPath=%s)", modelPath.c_str());
        return JNI_FALSE;
    }

    // 与主模型一致：在 CPU ExecutorScope 下创建/加载，降低 GPU 内存尖峰
    MNN::BackendConfig backendConfig;
    auto executor = MNN::Express::Executor::newExecutor(MNN_FORWARD_CPU, backendConfig, 1);
    MNN::Express::ExecutorScope scope(executor);

    const std::vector<std::string> backendOrder = {"cpu"};
    for (const std::string& backendType : backendOrder) {
        std::unique_ptr<MNN::Transformer::RerankerBase> rr;
        try {
            rr.reset(new MNN::Transformer::Qwen3Reranker(configPath));
            rr->setInstruct("Given a web search query, retrieve relevant passages that answer the query");
            MNN::Transformer::Llm* llm = rr->get_llm();
            if (!llm) {
                LOGE("Reranker load: get_llm() null, backend=%s", backendType.c_str());
                continue;
            }
            // Reranker 无 Draft/Eagle/Lookahead，仅 backend + 通用 MNN 调优（与端侧规则一致：质量/负载/耗时）
            std::string cfg = buildRunConfigJson(
                backendType, g_thread_num, g_tmp_path, g_use_cached_mmap,
                false /* lookaheadEnabled */, false /* useEagle */, {}, 0, 0, false /* useDraftModel */, {}
            );
            llm->set_config(cfg);
            rr->load();
            g_reranker = std::move(rr);
            const auto loadMs = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - loadT0).count();
            LOGI("LoadPerf: loadModelReranker total_ms=%lld backend=%s", (long long)loadMs, backendType.c_str());
            LOGI("Reranker load: success backend=%s (configPath=%s)", backendType.c_str(), configPath.c_str());
            return JNI_TRUE;
        } catch (const std::exception& e) {
            LOGW("Reranker load: backend=%s failed %s, try next", backendType.c_str(), e.what());
        } catch (...) {
            LOGW("Reranker load: backend=%s unknown exception, try next", backendType.c_str());
        }
    }
    LOGE("Reranker load: all backends failed (configPath=%s)", configPath.c_str());
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnRerankerNative_unloadModelRerankerNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> _l(g_rerank_mutex);
    g_reranker.reset();
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnRerankerNative_isLoadedRerankerNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> _l(g_rerank_mutex);
    return g_reranker ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_xmankevin_lightspot_native_MnnRerankerNative_rerankNative(JNIEnv* env, jobject, jstring query_, jobjectArray documents_) {
    const std::string query = jstringToString(env, query_);
    if (documents_ == nullptr) return nullptr;

    const jsize n = env->GetArrayLength(documents_);
    if (n <= 0) return nullptr;

    std::vector<std::string> documents;
    documents.reserve(static_cast<size_t>(n));
    for (jsize i = 0; i < n; i++) {
        jstring js = (jstring)env->GetObjectArrayElement(documents_, i);
        documents.push_back(jstringToString(env, js));
        env->DeleteLocalRef(js);
    }

    std::lock_guard<std::mutex> _l(g_rerank_mutex);
    if (!g_reranker) {
        LOGE("Reranker rerank: model not loaded");
        return nullptr;
    }

    const auto t0 = std::chrono::steady_clock::now();
    std::vector<float> scores;
    try {
        scores = g_reranker->compute_scores(query, documents);
    } catch (const std::exception& e) {
        LOGE("Reranker rerank: exception %s", e.what());
        return nullptr;
    } catch (...) {
        LOGE("Reranker rerank: unknown exception");
        return nullptr;
    }
    const auto totalMs = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
    LOGI("RerankPerf: rerank total_ms=%lld docs_count=%d", (long long)totalMs, (int)n);

    if (scores.size() != static_cast<size_t>(n)) {
        LOGE("Reranker rerank: score count %zu != document count %d", scores.size(), n);
        return nullptr;
    }

    jfloatArray out = env->NewFloatArray(n);
    if (out == nullptr) return nullptr;
    env->SetFloatArrayRegion(out, 0, n, scores.data());
    return out;
}

namespace {

/**
 * 将 MNN 写入 ostream 的片段在每次 flush 时回调到 Kotlin（decode 循环内通常每 token 一次 flush），
 * 并累积完整输出供 JNI 返回。
 */
class JniChunkStreambuf : public std::stringbuf {
public:
    JniChunkStreambuf(JNIEnv* env, jobject listener, MNN::Transformer::Llm* llmForCancel)
        : m_env(env), m_listener(listener), m_llm_for_cancel(llmForCancel) {
        if (m_listener) {
            jclass cls = m_env->GetObjectClass(m_listener);
            m_onChunk = m_env->GetMethodID(cls, "onChunk", "(Ljava/lang/String;)V");
            m_env->DeleteLocalRef(cls);
        }
    }

    const std::string& accumulated() const { return m_full; }
    bool garbageAborted() const { return m_garbage_aborted; }

protected:
    int sync() override {
        std::string s = str();
        str("");
        if (s.empty() && m_utf8_carry.empty()) return 0;
        m_full += s;
        std::string pending = m_utf8_carry + s;
        std::string complete;
        std::string remainder;
        splitUtf8CompletePrefix(pending, complete, remainder);
        m_utf8_carry = std::move(remainder);
        if (complete.empty()) return 0;

        // Plan C: streaming garbage detection — if the same chunk repeats >= 16 times, abort
        if (!m_garbage_aborted) {
            if (complete == m_last_chunk) {
                ++m_repeat_count;
                if (m_repeat_count >= 16) {
                    LOGW("JniChunkStreambuf: garbage detected (chunk '%s' repeated %d times), aborting",
                         complete.substr(0, 20).c_str(), m_repeat_count);
                    g_cancel_generation.store(true);
                    if (m_llm_for_cancel) {
                        try {
                            auto* ctx = const_cast<MNN::Transformer::LlmContext*>(m_llm_for_cancel->getContext());
                            if (ctx) ctx->status = MNN::Transformer::LlmStatus::USER_CANCEL;
                        } catch (...) {}
                    }
                    m_garbage_aborted = true;
                }
            } else {
                m_last_chunk = complete;
                m_repeat_count = 1;
            }
        }

        if (m_listener && m_onChunk) {
            const std::string safe = sanitizeForJniUtf8(complete);
            jstring jchunk = m_env->NewStringUTF(safe.c_str());
            if (jchunk) {
                m_env->CallVoidMethod(m_listener, m_onChunk, jchunk);
                m_env->DeleteLocalRef(jchunk);
                if (m_env->ExceptionCheck()) {
                    m_env->ExceptionDescribe();
                    m_env->ExceptionClear();
                }
            }
        }
        return 0;
    }

private:
    JNIEnv* m_env;
    jobject m_listener;
    MNN::Transformer::Llm* m_llm_for_cancel = nullptr;
    jmethodID m_onChunk = nullptr;
    std::string m_full;
    std::string m_utf8_carry;
    std::string m_last_chunk;
    int m_repeat_count = 0;
    bool m_garbage_aborted = false;
};

/** generate 结束或异常路径上关闭收件箱分流 logits 约束。 */
struct InboxTriageConstrainedGuard {
    MNN::Transformer::Llm* m_llm = nullptr;
    explicit InboxTriageConstrainedGuard(MNN::Transformer::Llm* llm) : m_llm(llm) {}
    ~InboxTriageConstrainedGuard() {
        if (m_llm) {
            m_llm->setInboxTriageConstrained(false, 0);
        }
    }
    InboxTriageConstrainedGuard(const InboxTriageConstrainedGuard&) = delete;
    InboxTriageConstrainedGuard& operator=(const InboxTriageConstrainedGuard&) = delete;
};

/** 单次 generate 内将主链采样切为 greedy（结构化 JSON / 翻译 / 摘要 freeform），退出时 merge 回 mixed。 */
struct StructuredSamplerGuard {
    MNN::Transformer::Llm* m_llm = nullptr;
    bool m_active = false;
    explicit StructuredSamplerGuard(MNN::Transformer::Llm* llm)
        : m_llm(llm),
          m_active(llm != nullptr &&
                   (g_structured_json_decode.load() || g_translation_greedy.load() || g_freeform_summary_greedy.load())) {
        if (m_active) {
            LOGI("GreedySamplerGuard: sampler -> greedy (structured=%d translation=%d freeform_summary=%d)",
                 g_structured_json_decode.load() ? 1 : 0,
                 g_translation_greedy.load() ? 1 : 0,
                 g_freeform_summary_greedy.load() ? 1 : 0);
            m_llm->set_config(R"({"sampler_type":"greedy"})");
        }
    }
    ~StructuredSamplerGuard() {
        if (m_active && m_llm) {
            m_llm->set_config(R"({"sampler_type":"mixed"})");
        }
    }
    StructuredSamplerGuard(const StructuredSamplerGuard&) = delete;
    StructuredSamplerGuard& operator=(const StructuredSamplerGuard&) = delete;
};

static void runGenerateBody(
    MNN::Transformer::Llm* llm,
    const std::string& systemPrompt,
    const std::string& userPrompt,
    int max_new_tokens,
    const std::string& prefixCacheKey,
    std::ostream& oss
) {
    if (!llm) return;
    prefetchCpuWeightPages("generate");
    // Fix 4: 设置取消检查，使 DraftModel 循环内能响应超时（requestCancelGeneration 的 try_to_lock 失败时仍可退出）
    llm->setCancelCheck([]() { return g_cancel_generation.load(); });
    // OpenCL 前缀文件与解码 KV 分开；Hexagon 不用这套文件。
    const bool allowPrefixCache = (g_last_backend == "mnn_cpu" || g_last_backend == "mnn_opencl");
    const bool use_prefix_cache = !prefixCacheKey.empty() && allowPrefixCache;

    // Fix 7 + Fix 37 A4: safety 与 max_all_tokens 4096 对齐。
    const auto* pre_ctx = llm->getContext();
    if (pre_ctx && pre_ctx->all_seq_len > 3072) {
        LOGW("generateNative: all_seq_len=%d approaching limit, forcing reset", pre_ctx->all_seq_len);
        llm->reset();
        zeroLlmContextCounters(llm);
    }

    // 整次生成（prefill + decode）的缺页与 CPU 时间；与 MNN 侧 [DecodeProf] 相减得 prefill 段占比。
    const ProcFaultCpu genFaultBegin = readProcFaultCpu();
    const auto genWallBegin = std::chrono::steady_clock::now();
    struct GenFaultReporter {
        const ProcFaultCpu& begin;
        const std::chrono::steady_clock::time_point& wallBegin;
        ~GenFaultReporter() {
            if (!begin.valid) return;
            const ProcFaultCpu end = readProcFaultCpu();
            if (!end.valid) return;
            const double wallMs = std::chrono::duration<double, std::milli>(
                std::chrono::steady_clock::now() - wallBegin).count();
            const long hzRaw = sysconf(_SC_CLK_TCK);
            const double hz = hzRaw > 0 ? static_cast<double>(hzRaw) : 100.0;
            const double cpuMs = 1000.0 *
                static_cast<double>((end.utime - begin.utime) + (end.stime - begin.stime)) / hz;
            LOGI("GenFault: majflt=+%lu minflt=+%lu cpu_ms=%.1f wall_ms=%.1f busy_ratio=%.2f",
                 end.majflt - begin.majflt, end.minflt - begin.minflt,
                 cpuMs, wallMs, wallMs > 0.0 ? (cpuMs / wallMs) : 0.0);
            // 与上一行同点采样：busy_ratio 掉下去时看 worst 是否同步收窄，即可区分
            // 「OEM 热控限频」与「应用自身调度问题」，无需再依赖 logcat 里的私有 gearVal。
            const CpuFreqCaps caps = readCpuFreqCaps();
            if (caps.valid) {
                LOGI("CpuCap: cores=%d worst=%.1f%% (%ldkHz) avg=%.1f%% active_big=%ld",
                     caps.cores, caps.worstRatio * 100.0, caps.worstKhz,
                     caps.avgRatio * 100.0, caps.activeBig);
            }
        }
    } _genFaultReporter{genFaultBegin, genWallBegin};

    auto dumpCtx = [](const char* label, const MNN::Transformer::LlmContext* ctx) {
        if (!ctx) { LOGW("generateNative [%s]: ctx=null", label); return; }
        const char* statusStr = "?";
        switch (ctx->status) {
            case MNN::Transformer::LlmStatus::NOT_LOADED:        statusStr = "NOT_LOADED"; break;
            case MNN::Transformer::LlmStatus::RUNNING:           statusStr = "RUNNING"; break;
            case MNN::Transformer::LlmStatus::NORMAL_FINISHED:   statusStr = "NORMAL_FINISHED"; break;
            case MNN::Transformer::LlmStatus::MAX_TOKENS_FINISHED: statusStr = "MAX_TOKENS_FINISHED"; break;
            case MNN::Transformer::LlmStatus::USER_CANCEL:       statusStr = "USER_CANCEL"; break;
            case MNN::Transformer::LlmStatus::INTERNAL_ERROR:    statusStr = "INTERNAL_ERROR"; break;
            case MNN::Transformer::LlmStatus::TIMEOUT:           statusStr = "TIMEOUT"; break;
        }
        LOGI("generateNative [%s]: status=%s(%d), prompt_len=%d, gen_seq_len=%d, all_seq_len=%d, "
             "prefill_us=%lld, decode_us=%lld, sample_us=%lld, output_tokens=%zu",
             label, statusStr, static_cast<int>(ctx->status),
             ctx->prompt_len, ctx->gen_seq_len, ctx->all_seq_len,
             (long long)ctx->prefill_us, (long long)ctx->decode_us, (long long)ctx->sample_us,
             ctx->output_tokens.size());
    };

    if (use_prefix_cache) {
        llm->reset(); // Fix 2: clear residual KV from previous chunk before prefix cache flow
        zeroLlmContextCounters(llm);
        StructuredSamplerGuard _structuredSampler(llm);
        llm->setPrefixCacheFile(prefixCacheKey, 0);
        MNN::Transformer::ChatMessages prefixMsgs;
        if (!systemPrompt.empty()) {
            prefixMsgs.emplace_back("system", systemPrompt);
        }
        prefixMsgs.emplace_back("user", "");
        std::string prefixStr = llm->apply_chat_template(prefixMsgs);
        std::vector<int> prefix_ids = llm->tokenizer_encode(prefixStr);
        dumpCtx("pre-init(prefix)", llm->getContext());
        llm->generate_init(&oss, nullptr);
        dumpCtx("post-init(prefix)", llm->getContext());

        if (g_cancel_generation.load()) {
            auto* ctx = const_cast<MNN::Transformer::LlmContext*>(llm->getContext());
            if (ctx) ctx->status = MNN::Transformer::LlmStatus::USER_CANCEL;
            LOGW("generateNative: cancel requested during init (prefix path)");
        } else {
            g_cancel_generation.store(false);
            llm->generate(prefix_ids, 0);
            dumpCtx("post-prefix-generate", llm->getContext());
            MNN::Transformer::ChatMessages msgs;
            if (!systemPrompt.empty()) {
                msgs.emplace_back("system", systemPrompt);
            }
            msgs.emplace_back("user", userPrompt);
            std::string fullPrompt = llm->apply_chat_template(msgs);
            LOGI("generateNative(prefix): full_template_len=%zu", fullPrompt.size());
            std::vector<int> full_ids = llm->tokenizer_encode(fullPrompt);
            LOGI("generateNative(prefix): full_ids=%zu, max_new_tokens=%d", full_ids.size(), max_new_tokens);
            {
                InboxTriageConstrainedGuard _inboxTriageGuard(llm);
                const int triageN = g_inbox_triage_expected_buckets.load();
                if (triageN > 0) {
                    llm->setInboxTriageConstrained(true, triageN);
                }
                llm->generate(full_ids, max_new_tokens);
            }
            dumpCtx("post-generate(prefix)", llm->getContext());
        }
    } else {
        llm->reset(); // Fix 1: clear residual KV from previous chunk
        zeroLlmContextCounters(llm);
        StructuredSamplerGuard _structuredSampler(llm);
        MNN::Transformer::ChatMessages msgs;
        if (!systemPrompt.empty()) {
            msgs.emplace_back("system", systemPrompt);
        }
        msgs.emplace_back("user", userPrompt);
        std::string prompt = llm->apply_chat_template(msgs);
        LOGI("generateNative: template_len=%zu, backend=%s", prompt.size(), g_last_backend.c_str());
        std::vector<int> input_ids = llm->tokenizer_encode(prompt);
        LOGI("generateNative: input_ids=%zu, max_new_tokens=%d", input_ids.size(), max_new_tokens);
        dumpCtx("pre-init", llm->getContext());
        llm->generate_init(&oss, nullptr);
        dumpCtx("post-init", llm->getContext());

        if (g_cancel_generation.load()) {
            auto* ctx = const_cast<MNN::Transformer::LlmContext*>(llm->getContext());
            if (ctx) ctx->status = MNN::Transformer::LlmStatus::USER_CANCEL;
            LOGW("generateNative: cancel requested during init");
        } else {
            g_cancel_generation.store(false);
            {
                InboxTriageConstrainedGuard _inboxTriageGuard(llm);
                const int triageN = g_inbox_triage_expected_buckets.load();
                if (triageN > 0) {
                    llm->setInboxTriageConstrained(true, triageN);
                }
                llm->generate(input_ids, max_new_tokens);
            }
            dumpCtx("post-generate", llm->getContext());
        }
    }
}

} // namespace

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_generateNative(JNIEnv* env, jobject, jstring systemPrompt_, jstring userPrompt_, jint maxNewTokensParam, jstring prefixCacheKey_) {
    const std::string systemPrompt = jstringToString(env, systemPrompt_);
    const std::string userPrompt = jstringToString(env, userPrompt_);
    const int max_new_tokens = (maxNewTokensParam <= 0) ? 8192 : static_cast<int>(maxNewTokensParam);
    const std::string prefixCacheKey = jstringToString(env, prefixCacheKey_);

    std::shared_ptr<MNN::Transformer::Llm> llm;
    {
        std::unique_lock<std::mutex> lock(g_llm_mutex);
        g_last_context_json.clear();
        if (!g_llm) return env->NewStringUTF("");
        if (g_active_llm) {
            LOGW("generateNative: another generation in progress, waiting up to 15s");
            for (int i = 0; i < 150 && g_active_llm; ++i) {
                lock.unlock();
                std::this_thread::sleep_for(std::chrono::milliseconds(100));
                lock.lock();
            }
            if (g_active_llm) {
                LOGW("generateNative: still active after 15s wait, returning empty");
                return env->NewStringUTF("");
            }
            LOGI("generateNative: previous generation completed, proceeding");
        }
        if (getMemAvailableMb() < 200) {
            LOGW("generateNative: memory critically low (< 200MB), attempting reset");
            if (g_llm) g_llm->reset();
            if (getMemAvailableMb() < 200) {
                LOGW("generateNative: still low memory after reset, skipping");
                return env->NewStringUTF("");
            }
            LOGI("generateNative: memory recovered after reset, proceeding");
        }
        llm = g_llm;
        g_active_llm = llm.get();
        g_cancel_generation.store(false);
    }

    pid_t tid = gettid();
    errno = 0;
    int origNice = getpriority(PRIO_PROCESS, tid);
    if (errno != 0) origNice = 0;
    // Fix 37 A2: nice=0 提升调度优先级，消除逐任务降速与 CPU 翻译延迟。
    setpriority(PRIO_PROCESS, tid, 0);
    // Fix 38 B1: RAII guard clears g_active_llm and restores nice on any exit (normal/exception).
    ActiveLlmGuard activeGuard{g_llm_mutex, tid, origNice};

    // Fix C: use GarbageGuardStreambuf for non-streaming path to detect ≥16 consecutive identical chars and abort early
    GarbageGuardStreambuf gbuf;
    std::ostream oss(&gbuf);
    try {
        runGenerateBody(llm.get(), systemPrompt, userPrompt, max_new_tokens, prefixCacheKey, oss);
    } catch (const std::exception& e) {
        LOGE("generateNative: exception during generate: %s", e.what());
    } catch (...) {
        LOGE("generateNative: unknown exception during generate");
    }
    if (gbuf.garbageAborted()) {
        LOGW("generateNative: garbage detected and aborted early");
        g_last_generation_was_garbage.store(true);
    } else {
        g_last_generation_was_garbage.store(false);
    }

    const std::string out = gbuf.accumulated();
    {
        std::lock_guard<std::mutex> lock(g_llm_mutex);
        const auto* ctx_post = llm->getContext();
        if (out.empty()) {
            LOGW("generateNative: output empty, gen_seq_len=%d, prompt_len=%d",
                 ctx_post ? ctx_post->gen_seq_len : -1,
                 ctx_post ? ctx_post->prompt_len : -1);
        }
        if (out.empty() && ctx_post && ctx_post->gen_seq_len > 0) {
            LOGW("generateNative: generated %d tokens but output empty (possible NaN logits)", ctx_post->gen_seq_len);
        }
        captureContextJson(llm.get());
        // g_active_llm cleared by ActiveLlmGuard on return
    }
    // Fix 24: sanitize before NewStringUTF — model output truncated at max_new_tokens
    // may end with an incomplete multi-byte UTF-8 sequence, which causes CheckJNI abort.
    return env->NewStringUTF(sanitizeForJniUtf8(out).c_str());
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_generateStreamingNative(
    JNIEnv* env,
    jobject,
    jstring systemPrompt_,
    jstring userPrompt_,
    jint maxNewTokensParam,
    jstring prefixCacheKey_,
    jobject listener
) {
    const std::string systemPrompt = jstringToString(env, systemPrompt_);
    const std::string userPrompt = jstringToString(env, userPrompt_);
    const int max_new_tokens = (maxNewTokensParam <= 0) ? 8192 : static_cast<int>(maxNewTokensParam);
    const std::string prefixCacheKey = jstringToString(env, prefixCacheKey_);

    std::shared_ptr<MNN::Transformer::Llm> llm;
    {
        std::unique_lock<std::mutex> lock(g_llm_mutex);
        g_last_context_json.clear();
        if (!g_llm) return env->NewStringUTF("");
        if (g_active_llm) {
            LOGW("generateStreamingNative: another generation in progress, waiting up to 15s");
            for (int i = 0; i < 150 && g_active_llm; ++i) {
                lock.unlock();
                std::this_thread::sleep_for(std::chrono::milliseconds(100));
                lock.lock();
            }
            if (g_active_llm) {
                LOGW("generateStreamingNative: still active after 15s wait, returning empty");
                return env->NewStringUTF("");
            }
            LOGI("generateStreamingNative: previous generation completed, proceeding");
        }
        if (getMemAvailableMb() < 200) {
            LOGW("generateStreamingNative: memory critically low (< 200MB), attempting reset");
            if (g_llm) g_llm->reset();
            if (getMemAvailableMb() < 200) {
                LOGW("generateStreamingNative: still low memory after reset, skipping");
                return env->NewStringUTF("");
            }
            LOGI("generateStreamingNative: memory recovered after reset, proceeding");
        }
        llm = g_llm;
        g_active_llm = llm.get();
        g_cancel_generation.store(false);
    }

    pid_t tid = gettid();
    errno = 0;
    int origNice = getpriority(PRIO_PROCESS, tid);
    if (errno != 0) origNice = 0;
    setpriority(PRIO_PROCESS, tid, 0);
    ActiveLlmGuard activeGuard{g_llm_mutex, tid, origNice};

    JniChunkStreambuf chunkBuf(env, listener, llm.get());
    std::ostream oss(&chunkBuf);
    try {
        runGenerateBody(llm.get(), systemPrompt, userPrompt, max_new_tokens, prefixCacheKey, oss);
    } catch (const std::exception& e) {
        LOGE("generateStreamingNative: exception during generate: %s", e.what());
    } catch (...) {
        LOGE("generateStreamingNative: unknown exception during generate");
    }
    oss.flush();
    g_last_generation_was_garbage.store(chunkBuf.garbageAborted());

    const std::string out = chunkBuf.accumulated();
    {
        std::lock_guard<std::mutex> lock(g_llm_mutex);
        const auto* ctx_post = llm->getContext();
        if (out.empty()) {
            LOGW("generateStreamingNative: output empty, gen_seq_len=%d, prompt_len=%d",
                 ctx_post ? ctx_post->gen_seq_len : -1,
                 ctx_post ? ctx_post->prompt_len : -1);
        }
        if (out.empty() && ctx_post && ctx_post->gen_seq_len > 0) {
            LOGW("generateStreamingNative: generated %d tokens but output empty (possible NaN logits)", ctx_post->gen_seq_len);
        }
        captureContextJson(llm.get());
    }
    return env->NewStringUTF(sanitizeForJniUtf8(out).c_str());
}

// --- Embedding JNI ---

// Embedding 加载：后端顺序由 Kotlin EmbeddingBackendPolicy（用户档位）解析后**显式传入**（opencl / cpu），
// native 不另存档位（消除 Kotlin/native 双真相）。
JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_loadModelEmbeddingNative(
    JNIEnv* env, jobject, jstring modelPath_, jobjectArray backendOrder_) {
    const auto loadT0 = std::chrono::steady_clock::now();
    const std::string modelPath = jstringToString(env, modelPath_);

    std::vector<std::string> backendOrder;
    if (backendOrder_ != nullptr) {
        const jsize n = env->GetArrayLength(backendOrder_);
        backendOrder.reserve(static_cast<size_t>(n));
        for (jsize i = 0; i < n; i++) {
            jstring js = (jstring)env->GetObjectArrayElement(backendOrder_, i);
            backendOrder.push_back(jstringToString(env, js));
            env->DeleteLocalRef(js);
        }
    }
    if (backendOrder.empty()) {
        LOGE("Embedding load: empty backend order (modelPath=%s)", modelPath.c_str());
        return JNI_FALSE;
    }

    std::lock_guard<std::mutex> _l(g_emb_mutex);

    const std::string configPath = inferConfigPath(modelPath);
    if (configPath.empty()) {
        LOGE("Embedding load: empty configPath (modelPath=%s)", modelPath.c_str());
        return JNI_FALSE;
    }
    LOGI("Embedding load: explicit order_front=%s order_size=%zu threads=%d power=%s",
         backendOrder.front().c_str(), backendOrder.size(), g_embedding_thread_num,
         g_embedding_power.c_str());

    for (const std::string& backendType : backendOrder) {
        std::unique_ptr<MNN::Transformer::Embedding> tryEmb(MNN::Transformer::Embedding::createEmbedding(configPath, false));
        if (!tryEmb) continue;
        // 线程数/power 按当前执行档位（CONCESSION/FULL）写入加载期 run-config。
        std::string cfg = buildRunConfigJson(backendType, g_embedding_thread_num, g_tmp_path, g_use_cached_mmap,
                                             false, false, {}, 0, 0, false, {}, {}, g_embedding_power);
        tryEmb->set_config(cfg);
        bool ok = false;
        try {
            ok = tryEmb->load();
        } catch (...) {
            ok = false;
        }
        if (ok) {
            g_embedding = std::move(tryEmb);
            g_embedding_backend = backendLabelForConfigBackend(backendType);
            const auto loadMs = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - loadT0).count();
            LOGI("LoadPerf: loadModelEmbedding total_ms=%lld backend=%s threads=%d", (long long)loadMs, backendType.c_str(), g_embedding_thread_num);
            LOGI("Embedding load: success backend=%s (configPath=%s)", backendType.c_str(), configPath.c_str());
            return JNI_TRUE;
        }
        LOGW("Embedding load: backend=%s failed, try next", backendType.c_str());
    }
    LOGE("Embedding load: all backends failed (configPath=%s)", configPath.c_str());
    return JNI_FALSE;
}

// 执行档位（PreVecExecutionProfile）写入：threadNum/power 在下次 Embedding 加载生效；
// nice/affinity 由 encodeBatchNative 每批入口施加。持 g_emb_mutex 与加载/encode 互斥。
JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_setEmbeddingComputeProfileNative(
    JNIEnv* env, jobject, jint threadNum, jstring power_, jint nice, jlong cpuMask) {
    const std::string power = jstringToString(env, power_);
    std::lock_guard<std::mutex> _l(g_emb_mutex);
    int t = (int)threadNum;
    if (t < 1) t = 1;
    if (t > 8) t = 8;
    g_embedding_thread_num = t;
    if (power == "low" || power == "normal" || power == "high") {
        g_embedding_power = power;
    } else {
        LOGW("setEmbeddingComputeProfile: ignore invalid power=%s", power.c_str());
    }
    int n = (int)nice;
    if (n < 0) n = 0;
    if (n > 19) n = 19;
    g_embedding_batch_nice = n;
    g_embedding_affinity_mask.store((long long)cpuMask);
    LOGI("setEmbeddingComputeProfile: threads=%d power=%s nice=%d mask=0x%llx",
         g_embedding_thread_num, g_embedding_power.c_str(), g_embedding_batch_nice,
         (unsigned long long)cpuMask);
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_getEmbeddingBackendNative(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> _l(g_emb_mutex);
    return env->NewStringUTF(g_embedding_backend.c_str());
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_unloadModelEmbeddingNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> _l(g_emb_mutex);
    g_embedding.reset();
    g_embedding_backend.clear();
}

// 非阻塞查询：0=未加载 1=已加载且 CPU 兼容 2=已加载但非 CPU 3=互斥锁占用（其它 Embedding JNI 进行中）
JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_queryEmbeddingStateNative(JNIEnv*, jobject) {
    std::unique_lock<std::mutex> lock(g_emb_mutex, std::try_to_lock);
    if (!lock.owns_lock()) return 3;
    return g_embedding ? 1 : 0;
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_isLoadedEmbeddingNative(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> _l(g_emb_mutex);
    return g_embedding ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_encodeNative(JNIEnv* env, jobject, jstring text_) {
    const std::string text = jstringToString(env, text_);
    const auto t0 = std::chrono::steady_clock::now();
    std::lock_guard<std::mutex> _l(g_emb_mutex);
    if (!g_embedding) return nullptr;

    MNN::Express::VARP vec;
    try {
        vec = g_embedding->txt_embedding(text);
    } catch (...) {
        LOGE("Embedding encode: exception during txt_embedding()");
        return nullptr;
    }
    if (vec.get() == nullptr) {
        LOGE("Embedding encode: txt_embedding returned null");
        return nullptr;
    }
    auto info = vec->getInfo();
    if (info == nullptr) return nullptr;
    const int size = (int)info->size;
    if (size <= 0) return nullptr;

    // Ensure data is ready on host.
    const float* ptr = vec->readMap<float>();
    if (ptr == nullptr) {
        LOGE("Embedding encode: readMap<float>() returned null");
        return nullptr;
    }

    jfloatArray out = env->NewFloatArray(size);
    if (out == nullptr) return nullptr;
    env->SetFloatArrayRegion(out, 0, size, ptr);
    const auto totalMs = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
    LOGI("EmbedPerf: encode total_ms=%lld", (long long)totalMs);
    return out;
}

static constexpr jsize kEmbedBatchChunkSize = 8;

JNIEXPORT jobjectArray JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_encodeBatchNative(JNIEnv* env, jobject, jobjectArray texts_) {
    if (texts_ == nullptr) return nullptr;
    const jsize n = env->GetArrayLength(texts_);
    if (n <= 0) return nullptr;

    // 批量预向量化执行档位（nice + CPU 亲和性）：按 PreVecExecutionProfile 写入的全局值每批施加。
    // - CONCESSION：nice=19 + 绑定排除最高频超大核簇（thread_num=1 时 MNN 主要在本调用线程计算，affinity 生效）；
    // - FULL：nice=0、不约束亲和性。
    // sched_setaffinity 失败（EPERM/无效掩码等）降级为仅 nice，不抛 JNI 异常；RAII 在所有返回路径恢复。
    struct EmbedBatchSchedGuard {
        pid_t tid;
        int origNice;
        bool niceActive;
        cpu_set_t origCpuSet;
        bool affinityActive;
        ~EmbedBatchSchedGuard() {
            if (niceActive) setpriority(PRIO_PROCESS, tid, origNice);
            if (affinityActive) sched_setaffinity(tid, sizeof(origCpuSet), &origCpuSet);
        }
    };
    pid_t _embTid = gettid();
    errno = 0;
    int _embOrigNice = getpriority(PRIO_PROCESS, _embTid);
    if (errno != 0) _embOrigNice = 0;
    EmbedBatchSchedGuard _embSchedGuard{_embTid, _embOrigNice, true, {}, false};
    setpriority(PRIO_PROCESS, _embTid, g_embedding_batch_nice);
    {
        const long long mask = g_embedding_affinity_mask.load();
        if (mask != 0) {
            if (sched_getaffinity(_embTid, sizeof(_embSchedGuard.origCpuSet), &_embSchedGuard.origCpuSet) == 0) {
                cpu_set_t target;
                CPU_ZERO(&target);
                int bits = 0;
                for (int cpu = 0; cpu < 64; cpu++) {
                    if ((mask >> cpu) & 1LL) {
                        CPU_SET(cpu, &target);
                        bits++;
                    }
                }
                if (bits > 0 && sched_setaffinity(_embTid, sizeof(target), &target) == 0) {
                    _embSchedGuard.affinityActive = true;
                } else {
                    static std::atomic<bool> s_affinityWarnLogged{false};
                    if (!s_affinityWarnLogged.exchange(true)) {
                        LOGW("encodeBatch: sched_setaffinity failed (errno=%d), degrade to nice-only", errno);
                    }
                }
            } else {
                static std::atomic<bool> s_affinityGetWarnLogged{false};
                if (!s_affinityGetWarnLogged.exchange(true)) {
                    LOGW("encodeBatch: sched_getaffinity failed (errno=%d), skip affinity", errno);
                }
            }
        }
    }

    const auto t0 = std::chrono::steady_clock::now();
    jclass floatArrayClass = env->FindClass("[F");
    if (floatArrayClass == nullptr) return nullptr;
    jobjectArray result = env->NewObjectArray(n, floatArrayClass, nullptr);
    if (result == nullptr) return nullptr;

    for (jsize start = 0; start < n; start += kEmbedBatchChunkSize) {
        const jsize chunkLen = (start + kEmbedBatchChunkSize <= n) ? kEmbedBatchChunkSize : (n - start);
        // 先在不持有 g_emb_mutex 的情况下将本批次文本从 JVM 提取到 std::string，减小持锁时间
        std::vector<std::string> textsChunk;
        textsChunk.reserve(static_cast<size_t>(chunkLen));
        for (jsize i = 0; i < chunkLen; i++) {
            const jsize idx = start + i;
            jstring js = (jstring)env->GetObjectArrayElement(texts_, idx);
            std::string text = jstringToString(env, js);
            env->DeleteLocalRef(js);
            textsChunk.emplace_back(std::move(text));
        }
        {
            std::lock_guard<std::mutex> _l(g_emb_mutex);
            if (!g_embedding) return nullptr;
            for (jsize i = 0; i < chunkLen; i++) {
                const jsize idx = start + i;
                MNN::Express::VARP vec;
                try {
                    vec = g_embedding->txt_embedding(textsChunk[static_cast<size_t>(i)]);
                } catch (...) {
                    LOGE("Embedding encodeBatch: exception at index %d", (int)idx);
                    return nullptr;
                }
                if (vec.get() == nullptr) {
                    LOGE("Embedding encodeBatch: txt_embedding returned null at index %d", (int)idx);
                    return nullptr;
                }
                auto info = vec->getInfo();
                if (info == nullptr) return nullptr;
                const int size = (int)info->size;
                if (size <= 0) return nullptr;
                const float* ptr = vec->readMap<float>();
                if (ptr == nullptr) return nullptr;

                jfloatArray arr = env->NewFloatArray(size);
                if (arr == nullptr) return nullptr;
                env->SetFloatArrayRegion(arr, 0, size, ptr);
                env->SetObjectArrayElement(result, idx, arr);
                env->DeleteLocalRef(arr);
            }
        }
        if (env->ExceptionCheck()) return nullptr;
    }

    const auto totalMs = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
    const long long avgMs = n > 0 ? (totalMs / n) : 0;
    LOGI("EmbedPerf: encodeBatch total_ms=%lld items_count=%d avg_per_item_ms=%lld", (long long)totalMs, (int)n, (long long)avgMs);
    return result;
}

// --- TTS: DISABLED (client does not use MNN TTS) ---
// Stub JNI exports so Kotlin MnnTtsNative class still links without errors.

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_loadModelTtsNative(JNIEnv*, jobject, jstring, jstring) {
    LOGE("TTS disabled at compile time");
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_unloadModelTtsNative(JNIEnv*, jobject) {}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_getLastErrorTtsNative(JNIEnv* env, jobject) {
    return env->NewStringUTF("tts_disabled");
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_isLoadedTtsNative(JNIEnv*, jobject) {
    return JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_synthesizeToPcmNative(JNIEnv*, jobject, jstring, jstring) {
    return nullptr;
}

// --- 动态形状检测（供校验按钮合并反馈）---

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_checkModelDynamicShapeNative(JNIEnv* env, jobject, jstring modelPath_) {
    const std::string modelPath = jstringToString(env, modelPath_);
    const std::string mnnPath = inferMnnFileForDynamicShapeCheck(modelPath);
    if (mnnPath.empty()) {
        LOGE("checkModelDynamicShape: empty mnn path (modelPath=%s)", modelPath.c_str());
        return -1;
    }
    namespace fs = std::filesystem;
    if (!fs::exists(mnnPath)) {
        LOGE("checkModelDynamicShape: file not found %s", mnnPath.c_str());
        return -1;
    }
    MNN::Interpreter* interp = MNN::Interpreter::createFromFile(mnnPath.c_str());
    if (!interp) {
        LOGE("checkModelDynamicShape: createFromFile failed %s", mnnPath.c_str());
        return -1;
    }
    std::unique_ptr<MNN::Interpreter, void(*)(MNN::Interpreter*)> interpreter(interp, MNN::Interpreter::destroy);
    
    namespace fs = std::filesystem;
    fs::path mnnFilePath(mnnPath);
    fs::path parentDir = mnnFilePath.parent_path();
    std::string mnnFileName = mnnFilePath.filename().string();
    
    // 使用 CPU 后端进行动态形状检测（最稳定，不依赖 GPU）
    MNN::ScheduleConfig config;
    config.type = MNN_FORWARD_CPU;
    config.numThread = 1;
    
    MNN::Session* session = nullptr;
    
    // 策略 1：不设置 setExternalFile，先尝试 createSession（部分 MNN 会在同目录自动查找 .weight）
    try {
        session = interpreter->createSession(config);
        if (session) LOGI("checkModelDynamicShape: createSession ok without setExternalFile");
    } catch (...) {
        LOGE("checkModelDynamicShape: createSession threw exception (no external file) %s", mnnPath.c_str());
    }
    
    // 策略 2：若失败且存在 .weight 文件，则 setExternalFile 后重试（128 对齐 / 文件大小 / 0 由后端决定）
    fs::path weightPath = parentDir / (mnnFileName + ".weight");
    if (!fs::exists(weightPath)) weightPath = parentDir / "llm.mnn.weight";
    
    if (!session && fs::exists(weightPath)) {
        for (int attempt = 0; attempt < 3 && !session; attempt++) {
            interpreter.reset(nullptr);
            MNN::Interpreter* interp2 = MNN::Interpreter::createFromFile(mnnPath.c_str());
            if (!interp2) break;
            interpreter.reset(interp2);
            size_t extParam = 0;
            if (attempt == 0) extParam = 128;
            else if (attempt == 1) {
                try { extParam = fs::file_size(weightPath); } catch (...) { break; }
            }
            interp2->setExternalFile(weightPath.string().c_str(), extParam);
            LOGI("checkModelDynamicShape: retry setExternalFile(..., %zu): %s", extParam, weightPath.string().c_str());
            try {
                session = interp2->createSession(config);
                if (session) LOGI("checkModelDynamicShape: createSession ok (attempt=%d)", attempt + 1);
            } catch (...) {}
        }
    }
    
    if (!session) {
        LOGE("checkModelDynamicShape: createSession returned null %s", mnnPath.c_str());
        return -1;
    }
    const auto& inputAll = interpreter->getSessionInputAll(session);
    if (inputAll.empty()) {
        LOGW("checkModelDynamicShape: no inputs found %s", mnnPath.c_str());
        return -1;
    }
    LOGI("checkModelDynamicShape: found %zu input(s)", inputAll.size());
    
    // 优先 input_ids（LLM），其次 src_ids（翻译等）
    std::string targetName;
    if (inputAll.find("input_ids") != inputAll.end()) {
        targetName = "input_ids";
    } else if (inputAll.find("src_ids") != inputAll.end()) {
        targetName = "src_ids";
    } else {
        targetName = inputAll.begin()->first;
        LOGI("checkModelDynamicShape: using first input '%s'", targetName.c_str());
    }
    
    MNN::Tensor* inputTensor = nullptr;
    try {
        inputTensor = interpreter->getSessionInput(session, targetName.c_str());
    } catch (...) {
        LOGE("checkModelDynamicShape: getSessionInput threw exception for '%s'", targetName.c_str());
        return -1;
    }
    if (!inputTensor) {
        LOGW("checkModelDynamicShape: getSessionInput returned null for '%s'", targetName.c_str());
        return -1;
    }
    
    std::vector<int> dims;
    try {
        dims = inputTensor->shape();
    } catch (...) {
        LOGE("checkModelDynamicShape: tensor->shape() threw exception");
        return -1;
    }
    
    if (dims.empty()) {
        LOGW("checkModelDynamicShape: tensor shape is empty");
        return -1;
    }
    
    bool isDynamic = false;
    for (int d : dims) {
        if (d == -1) {
            isDynamic = true;
            break;
        }
    }
    // 格式化 dims 用于日志
    std::ostringstream dimsStr;
    for (size_t i = 0; i < dims.size(); ++i) {
        if (i > 0) dimsStr << ",";
        dimsStr << dims[i];
    }
    LOGI("checkModelDynamicShape: path=%s input=%s dims=[%s] dynamic=%d", 
         mnnPath.c_str(), targetName.c_str(), dimsStr.str().c_str(), isDynamic ? 1 : 0);
    return isDynamic ? 1 : 0;
}

} // extern "C"

