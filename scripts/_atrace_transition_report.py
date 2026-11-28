#!/usr/bin/env python3
"""把 atrace 文本拆成「文章开/关过渡窗内的帧时间去向」。

用途：判断过渡掉帧是组合（Compose recompose / measure / layout）还是绘制/GPU 造成的，
不依赖 trace_processor 二进制（外网拉不到）。

用法：python3 scripts/_atrace_transition_report.py <atrace.txt> <应用进程名关键字>
"""
import re
import sys
from collections import defaultdict

LINE = re.compile(
    r"^\s*(?P<tname>.+?)-(?P<tid>\d+)\s+\(\s*(?P<pid>[\d-]+)\)\s+\[\d+\]\s+\S+\s+"
    r"(?P<ts>\d+\.\d+): tracing_mark_write: (?P<body>.*)$"
)


def parse(path):
    """→ {tid: [(name, start_s, dur_s, depth)]}, {tid: thread_name}, pid_of_thread"""
    stacks = defaultdict(list)
    slices = defaultdict(list)
    tnames = {}
    tpid = {}
    with open(path, errors="replace") as fh:
        for line in fh:
            m = LINE.match(line)
            if not m:
                continue
            body = m.group("body")
            tid = int(m.group("tid"))
            ts = float(m.group("ts"))
            tnames[tid] = m.group("tname").strip()
            pid = m.group("pid")
            if pid.isdigit():
                tpid[tid] = int(pid)
            if body.startswith("B|"):
                parts = body.split("|", 2)
                name = parts[2] if len(parts) > 2 else ""
                stacks[tid].append((name, ts))
            elif body.startswith("E"):
                if stacks[tid]:
                    name, start = stacks[tid].pop()
                    slices[tid].append((name, start, ts - start, len(stacks[tid])))
    return slices, tnames, tpid


def main():
    path = sys.argv[1]
    key = sys.argv[2] if len(sys.argv) > 2 else "lightspot"
    slices, tnames, tpid = parse(path)

    app_pids = {p for t, p in tpid.items() if key in tnames.get(t, "")}
    app_tids = {t for t, p in tpid.items() if p in app_pids}
    if not app_tids:
        print("找不到应用线程，关键字：", key)
        return

    ui_tid = next(
        (t for t in app_tids if tnames.get(t, "").startswith(key[:12])), None
    )
    render_tids = [t for t in app_tids if "RenderThread" in tnames.get(t, "")]

    frames = [
        (s, d)
        for t in app_tids
        for (n, s, d, depth) in slices[t]
        if n.startswith("Choreographer#doFrame")
    ]
    frames.sort()
    print(f"应用线程数={len(app_tids)} UI tid={ui_tid} RenderThread={render_tids}")
    print(f"doFrame 总数={len(frames)}")
    if not frames:
        return

    jank = [(s, d) for s, d in frames if d > 0.016]
    bad = [(s, d) for s, d in frames if d > 0.032]
    print(f"  >16ms: {len(jank)}  >32ms: {len(bad)}  最长={max(d for _, d in frames) * 1000:.1f}ms")

    # 过渡窗：以 ArticleDetailOverlay 相关 LS. 切片或 doFrame 密集段为准，这里取全部 jank 帧
    print("\n=== jank 帧（>16ms）内部耗时构成 top ===")
    buckets = defaultdict(lambda: [0.0, 0])
    for t in app_tids:
        for (n, s, d, depth) in slices[t]:
            if depth == 0:
                continue
            for fs, fd in jank:
                if fs <= s < fs + fd:
                    key_n = re.sub(r"\s*\(.*", "", n)[:70]
                    buckets[key_n][0] += d
                    buckets[key_n][1] += 1
                    break
    for n, (tot, cnt) in sorted(buckets.items(), key=lambda x: -x[1][0])[:25]:
        print(f"  {tot * 1000:9.1f}ms  x{cnt:<5} {n}")

    print("\n=== 全窗切片总耗时 top（应用进程，按名字聚合）===")
    agg = defaultdict(lambda: [0.0, 0])
    for t in app_tids:
        for (n, s, d, depth) in slices[t]:
            key_n = re.sub(r"\s*\(.*", "", n)[:70]
            agg[key_n][0] += d
            agg[key_n][1] += 1
    for n, (tot, cnt) in sorted(agg.items(), key=lambda x: -x[1][0])[:30]:
        print(f"  {tot * 1000:9.1f}ms  x{cnt:<6} {n}")

    print("\n=== LS.* 自有埋点 ===")
    for n, (tot, cnt) in sorted(agg.items(), key=lambda x: -x[1][0]):
        if n.startswith("LS."):
            print(f"  {tot * 1000:9.1f}ms  x{cnt:<6} {n}")

    print("\n=== Compose 相关切片 ===")
    for n, (tot, cnt) in sorted(agg.items(), key=lambda x: -x[1][0]):
        if "ompose" in n or "ecompos" in n:
            print(f"  {tot * 1000:9.1f}ms  x{cnt:<6} {n}")


if __name__ == "__main__":
    main()
