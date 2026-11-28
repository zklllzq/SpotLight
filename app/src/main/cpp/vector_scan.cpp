#include <jni.h>

#include <cstdint>
#include <cstring>
#include <vector>

#include "vector_scan_core.h"

/**
 * int8 量化向量 top-k。codes 为 count×dim 行主序，scales[i] 为第 i 行反量化系数；
 * 近似余弦 = dot(code_i, query) × scales[i] × queryScale。
 * 返回 [row0, scoreBits0, row1, scoreBits1, ...]（按分数降序），参数非法时返回 null。
 */
extern "C" JNIEXPORT jintArray JNICALL
Java_com_xmankevin_lightspot_data_llm_aisearch_PackedVectorIndex_nativeTopKInt8(
    JNIEnv* env,
    jclass,
    jbyteArray codesArr,
    jfloatArray scalesArr,
    jbyteArray queryArr,
    jfloat queryScale,
    jint count,
    jint dim,
    jint k
) {
    if (count <= 0 || dim <= 0 || dim > 65536 || k <= 0) return nullptr;
    const int64_t needCodes = static_cast<int64_t>(count) * static_cast<int64_t>(dim);
    if (static_cast<int64_t>(env->GetArrayLength(codesArr)) < needCodes) return nullptr;
    if (env->GetArrayLength(scalesArr) < count) return nullptr;
    if (env->GetArrayLength(queryArr) != dim) return nullptr;

    std::vector<lightspot::ScoredRow> hits;
    // Critical 区间内不得调用其它 JNI；只做纯计算。
    auto* codes = static_cast<const int8_t*>(env->GetPrimitiveArrayCritical(codesArr, nullptr));
    auto* scales = static_cast<const float*>(env->GetPrimitiveArrayCritical(scalesArr, nullptr));
    auto* query = static_cast<const int8_t*>(env->GetPrimitiveArrayCritical(queryArr, nullptr));
    const bool pinned = codes != nullptr && scales != nullptr && query != nullptr;
    if (pinned) lightspot::topKInt8(codes, scales, query, queryScale, count, dim, k, hits);
    if (query != nullptr) env->ReleasePrimitiveArrayCritical(queryArr, const_cast<int8_t*>(query), JNI_ABORT);
    if (scales != nullptr) env->ReleasePrimitiveArrayCritical(scalesArr, const_cast<float*>(scales), JNI_ABORT);
    if (codes != nullptr) env->ReleasePrimitiveArrayCritical(codesArr, const_cast<int8_t*>(codes), JNI_ABORT);
    if (!pinned) return nullptr;

    const int found = static_cast<int>(hits.size());
    std::vector<jint> packed(static_cast<size_t>(found) * 2);
    for (int i = 0; i < found; ++i) {
        jint bits = 0;
        std::memcpy(&bits, &hits[static_cast<size_t>(i)].score, sizeof(bits));
        packed[static_cast<size_t>(i) * 2] = hits[static_cast<size_t>(i)].row;
        packed[static_cast<size_t>(i) * 2 + 1] = bits;
    }
    jintArray out = env->NewIntArray(found * 2);
    if (out != nullptr && found > 0) env->SetIntArrayRegion(out, 0, found * 2, packed.data());
    return out;
}
