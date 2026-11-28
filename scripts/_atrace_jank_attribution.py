#!/usr/bin/env python3
"""jank 帧归因：每个 >16ms 帧落在哪个阶段，主线程花在哪，同时刻别的线程在干什么。

用法：python3 scripts/_atrace_jank_attribution.py <atrace.txt>
"""
import re
import sys
from collections import defaultdict

sys.path.insert(0, __file__.rsplit("/", 1)[0])
from _atrace_transition_report import parse  # noqa: E402

KEY = "lightspot"
# 与掉帧竞争 CPU / 触发停顿的后台活动
BACKGROUND_PATTERNS = {
    "大图解码": re.compile(r"ImageDecoder#decodeBitmap|Decoding \d+x\d+ bitmap"),
    "GC": re.compile(r"concurrent mark compact GC|MarkingPhase|CompactionPhase|ProcessMarkStack"),
    "基线编译": re.compile(r"Compiling baseline"),
}
# 主线程帧内耗时归类
MAIN_BUCKETS = [
    ("组合 Recomposer:recompose", re.compile(r"^Recomposer:recompose$")),
    ("测量布局 measureAndLayout", re.compile(r"^AndroidOwner:measureAndLayout$")),
    ("绘制 Record View#draw", re.compile(r"^Record View#draw$")),
    ("基线编译 Compiling baseline", re.compile(r"^Compiling baseline")),
]


def main():
    slices, tnames, tpid = parse(sys.argv[1])
    app_pids = {p for t, p in tpid.items() if KEY in tnames.get(t, "")}
    app_tids = {t for t, p in tpid.items() if p in app_pids}

    frames = sorted(
        (s, d, t)
        for t in app_tids
        for (n, s, d, _dep) in slices[t]
        if n.startswith("Choreographer#doFrame")
    )
    jank = [(s, d, t) for s, d, t in frames if d > 0.016]

    # 过渡窗锚点
    anchors = sorted(
        (s, n)
        for t in app_tids
        for (n, s, d, _dep) in slices[t]
        if n.startswith("LS.Article.openArticle.entry") or n.startswith("LS.Home.direct.draw")
    )
    print("=== 过渡锚点 ===")
    for s, n in anchors:
        print(f"  {s:.3f}  {n}")

    bg = defaultdict(list)
    for t in app_tids:
        for (n, s, d, _dep) in slices[t]:
            for label, pat in BACKGROUND_PATTERNS.items():
                if pat.search(n):
                    bg[label].append((s, s + d))

    print(f"\n=== {len(jank)} 个 jank 帧逐帧归因 ===")
    print(f"{'起点s':>11} {'帧ms':>7} | 主线程内部（ms）                        | 同时刻后台")
    totals = defaultdict(float)
    overlap_count = defaultdict(int)
    for fs, fd, ftid in jank:
        parts = []
        for label, pat in MAIN_BUCKETS:
            tot = sum(
                d
                for (n, s, d, dep) in slices[ftid]
                if dep > 0 and fs <= s < fs + fd and pat.match(n)
            )
            if tot > 0.0005:
                parts.append(f"{label.split()[0]}={tot * 1000:.1f}")
                totals[label] += tot
        hits = []
        for label, spans in bg.items():
            if any(bs < fs + fd and be > fs for bs, be in spans):
                hits.append(label)
                overlap_count[label] += 1
        print(f"{fs:11.3f} {fd * 1000:7.1f} | {', '.join(parts):40s} | {', '.join(hits)}")

    print("\n=== jank 帧主线程耗时合计 ===")
    for label, tot in sorted(totals.items(), key=lambda x: -x[1]):
        print(f"  {tot * 1000:8.1f}ms  均 {tot * 1000 / len(jank):5.1f}ms/帧  {label}")

    print("\n=== jank 帧与后台活动重叠率 ===")
    for label, cnt in sorted(overlap_count.items(), key=lambda x: -x[1]):
        print(f"  {cnt:3d}/{len(jank)}  {cnt * 100 // len(jank):3d}%  {label}")


if __name__ == "__main__":
    main()
