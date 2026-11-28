#!/usr/bin/env python3
"""解析 sample-thread-cpu.sh 的输出，判定 decode 慢态是否为「计算线程被收拢到少数核」。

判据：取每个采样点上 CPU 时间增量最大的 N 个线程（即真正在算的 MNN worker），
统计它们此刻占用的 **不同** 核数。若快态占 4 个核、慢态塌到 1~2 个核，则线程堆叠成立。
"""
import sys
from collections import defaultdict

PROC_FIELD_AFTER_PAREN = 37  # /proc/pid/stat 第 39 字段 processor，')' 之后第 37 个
UTIME_AFTER_PAREN = 12       # 第 14 字段 utime
STIME_AFTER_PAREN = 13       # 第 15 字段 stime
STATE_AFTER_PAREN = 1        # 第 3 字段 state


def parse_stat(line):
    rp = line.rfind(')')
    if rp < 0:
        return None
    head = line[:rp]
    lp = head.find('(')
    if lp < 0:
        return None
    try:
        tid = int(head[:lp].strip())
    except ValueError:
        return None
    comm = head[lp + 1:]
    parts = line[rp + 1:].split()
    if len(parts) < PROC_FIELD_AFTER_PAREN:
        return None
    try:
        return {
            'tid': tid,
            'comm': comm,
            'state': parts[STATE_AFTER_PAREN - 1],
            'utime': int(parts[UTIME_AFTER_PAREN - 1]),
            'stime': int(parts[STIME_AFTER_PAREN - 1]),
            'cpu': int(parts[PROC_FIELD_AFTER_PAREN - 1]),
        }
    except (ValueError, IndexError):
        return None


def load(path):
    samples = []
    wall_start = up_start = None
    cur = None
    with open(path, 'r', errors='replace') as f:
        for line in f:
            if line.startswith('WALLSTART'):
                p = line.split()
                wall_start, up_start = float(p[1]), float(p[3])
            elif line.startswith('=T '):
                if cur:
                    samples.append(cur)
                cur = {'up': float(line[3:].strip()), 'freq': [], 'threads': [], 'active_big': -1}
            elif line.startswith('=F '):
                if cur is not None:
                    cur['freq'] = [int(x) for x in line[3:].split() if x.isdigit()]
            elif line.startswith('=C '):
                if cur is not None:
                    v = line[3:].strip()
                    cur['active_big'] = int(v) if v.isdigit() else -1
            elif cur is not None and line and line[0].isdigit():
                t = parse_stat(line.rstrip('\n'))
                if t:
                    cur['threads'].append(t)
    if cur:
        samples.append(cur)
    return samples, wall_start, up_start


def main():
    path = sys.argv[1]
    top_n = int(sys.argv[2]) if len(sys.argv) > 2 else 5
    samples, wall_start, up_start = load(path)
    if not samples or wall_start is None:
        print('no samples')
        return
    print(f'samples={len(samples)} threads_per_sample≈{len(samples[0]["threads"])}')

    import datetime
    def wall(up):
        ts = wall_start + (up - up_start)
        return datetime.datetime.fromtimestamp(ts).strftime('%H:%M:%S.%f')[:-3]

    rows = []
    for i in range(1, len(samples)):
        prev = {t['tid']: t for t in samples[i - 1]['threads']}
        cur = samples[i]
        dt = cur['up'] - samples[i - 1]['up']
        if dt <= 0:
            continue
        deltas = []
        for t in cur['threads']:
            p = prev.get(t['tid'])
            if not p:
                continue
            d = (t['utime'] + t['stime']) - (p['utime'] + p['stime'])
            if d > 0:
                deltas.append((d, t))
        deltas.sort(key=lambda x: -x[0])
        hot = deltas[:top_n]
        if not hot:
            continue
        total_ticks = sum(d for d, _ in deltas)
        # 100 tick/s；dt 秒内满载 1 核 = 100*dt tick
        busy = total_ticks / (100.0 * dt)
        cores = sorted({t['cpu'] for _, t in hot})
        hot_ticks = sum(d for d, _ in hot)
        f = cur['freq']
        rows.append({
            'wall': wall(cur['up']), 'busy': busy, 'cores': cores,
            'ncore': len(cores), 'hot': hot_ticks / (100.0 * dt),
            'nthread': len(deltas),
            'f67': (f[6] // 1000, f[7] // 1000) if len(f) >= 8 else (0, 0),
            'f0': f[0] // 1000 if f else 0,
            'big': cur.get('active_big', -1),
            'names': [(t['tid'], t['cpu'], d) for d, t in hot],
        })

    print('\n=== 逐采样点（仅列 busy>0.5 的点）===')
    print('时间          busy  hot_busy 核数 占用核        线程数 大核活跃 cpu0MHz cpu6/7MHz')
    for r in rows:
        if r['busy'] < 0.5:
            continue
        print(f"{r['wall']}  {r['busy']:4.2f}  {r['hot']:4.2f}   {r['ncore']}   "
              f"{str(r['cores']):14s} {r['nthread']:3d}     {r['big']:2d}    "
              f"{r['f0']:5d}  {r['f67'][0]}/{r['f67'][1]}")

    print('\n=== 核心判据：busy 分档 × 大核活跃数 ===')
    cross = defaultdict(lambda: defaultdict(int))
    for r in rows:
        if r['busy'] < 0.5:
            continue
        k = '快态 busy>=3.0' if r['busy'] >= 3.0 else ('中 1.8~3.0' if r['busy'] >= 1.8 else '慢态 busy<1.8')
        cross[k][r['big']] += 1
    for k in ['快态 busy>=3.0', '中 1.8~3.0', '慢态 busy<1.8']:
        if k in cross:
            print(f'{k}: active_cpus 分布 = {dict(sorted(cross[k].items()))}')

    # 按 busy 分档统计占用核数
    print('\n=== 按 busy 分档：热线程占用的不同核数 ===')
    buckets = defaultdict(list)
    for r in rows:
        if r['busy'] < 0.5:
            continue
        k = '快态 busy>=3.0' if r['busy'] >= 3.0 else ('中 1.8~3.0' if r['busy'] >= 1.8 else '慢态 busy<1.8')
        buckets[k].append(r)
    for k in ['快态 busy>=3.0', '中 1.8~3.0', '慢态 busy<1.8']:
        v = buckets.get(k, [])
        if not v:
            continue
        avg_core = sum(r['ncore'] for r in v) / len(v)
        avg_busy = sum(r['busy'] for r in v) / len(v)
        dist = defaultdict(int)
        for r in v:
            dist[r['ncore']] += 1
        core_use = defaultdict(int)
        for r in v:
            for c in r['cores']:
                core_use[c] += 1
        print(f'{k}: n={len(v)} 平均busy={avg_busy:.2f} 平均占用核数={avg_core:.2f} '
              f'核数分布={dict(sorted(dist.items()))}')
        print(f'    各核被用到的次数={dict(sorted(core_use.items()))}')


if __name__ == '__main__':
    main()
