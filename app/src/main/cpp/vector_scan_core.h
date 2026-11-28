#pragma once

#include <algorithm>
#include <cstdint>
#include <queue>
#include <vector>

#if defined(__aarch64__)
#include <arm_neon.h>
#endif

namespace lightspot {

/** int8 · int8 点积（int32 累加）。dim ≤ 65536 时 int16 两两相加后再并入 int32，不会溢出。 */
inline int32_t dotInt8(const int8_t* a, const int8_t* b, int dim) {
    int d = 0;
    int32_t sum = 0;
#if defined(__aarch64__)
    int32x4_t acc0 = vdupq_n_s32(0);
    int32x4_t acc1 = vdupq_n_s32(0);
    for (; d + 16 <= dim; d += 16) {
        const int8x16_t va = vld1q_s8(a + d);
        const int8x16_t vb = vld1q_s8(b + d);
        acc0 = vpadalq_s16(acc0, vmull_s8(vget_low_s8(va), vget_low_s8(vb)));
        acc1 = vpadalq_s16(acc1, vmull_high_s8(va, vb));
    }
    for (; d + 8 <= dim; d += 8) {
        acc0 = vpadalq_s16(acc0, vmull_s8(vld1_s8(a + d), vld1_s8(b + d)));
    }
    sum = vaddvq_s32(vaddq_s32(acc0, acc1));
#endif
    for (; d < dim; ++d) sum += static_cast<int32_t>(a[d]) * static_cast<int32_t>(b[d]);
    return sum;
}

struct ScoredRow {
    float score;
    int32_t row;
};

/**
 * 近似余弦 top-k：score_i = dot(codes_i, query) × scales[i] × queryScale。
 * 写入 [out]（按分数降序），返回条数。大小为 k 的小顶堆，O(count·dim + count·log k)。
 */
inline int topKInt8(
    const int8_t* codes,
    const float* scales,
    const int8_t* query,
    float queryScale,
    int32_t count,
    int dim,
    int k,
    std::vector<ScoredRow>& out
) {
    const int take = std::min<int>(k, count);
    auto worseOnTop = [](const ScoredRow& lhs, const ScoredRow& rhs) { return lhs.score > rhs.score; };
    std::vector<ScoredRow> storage;
    storage.reserve(static_cast<size_t>(take));
    std::priority_queue<ScoredRow, std::vector<ScoredRow>, decltype(worseOnTop)> heap(worseOnTop, std::move(storage));
    for (int32_t i = 0; i < count; ++i) {
        const int8_t* row = codes + static_cast<size_t>(i) * static_cast<size_t>(dim);
        const float score = static_cast<float>(dotInt8(row, query, dim)) * scales[i] * queryScale;
        if (static_cast<int>(heap.size()) < take) {
            heap.push(ScoredRow{score, i});
        } else if (score > heap.top().score) {
            heap.pop();
            heap.push(ScoredRow{score, i});
        }
    }
    const int found = static_cast<int>(heap.size());
    out.assign(static_cast<size_t>(found), ScoredRow{0.f, 0});
    for (int slot = found - 1; slot >= 0; --slot) {
        out[static_cast<size_t>(slot)] = heap.top();
        heap.pop();
    }
    return found;
}

}  // namespace lightspot
