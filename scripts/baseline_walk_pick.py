#!/usr/bin/env python3
"""baseline 进页选点。只根据最近一次 observe.ui.screen 判断目标能不能开。"""

from __future__ import annotations

import json
import pathlib
import sys


def latest_screen(root: pathlib.Path) -> list[dict]:
    files = sorted(
        (root / "cli-sessions").glob("session-*/commands/*/response.json"),
        key=lambda p: p.stat().st_mtime,
    )
    if not files:
        raise SystemExit("没有观察结果")
    data = json.loads(files[-1].read_text(encoding="utf-8"))
    return (((data.get("observe") or {}).get("ui") or {}).get("screen") or [])


def _box(node: dict) -> tuple[float, float, float, float]:
    return (
        float(node.get("left") or 0),
        float(node.get("top") or 0),
        float(node.get("right") or 0),
        float(node.get("bottom") or 0),
    )


def lane_of(nodes: list[dict], screen_w: float, screen_h: float) -> tuple[float, float]:
    """列表空档。上沿避开筛选和横屏顶栏，下沿避开回顶钮和竖屏底栏。"""
    top = 0.0
    bottom = screen_h
    rail_top = None
    rail_h = None
    landscape = screen_w > screen_h
    for node in nodes:
        node_id = str(node.get("id") or "")
        left, node_top, right, node_bottom = _box(node)
        if node_id.startswith(("home.filter.", "home.search", "home.feed.mode")):
            top = max(top, node_bottom)
        if node_id == "list.top.home":
            bottom = min(bottom, node_top)
        if node_id.startswith("nav.tab."):
            width = right - left
            height = node_bottom - node_top
            if landscape and left < 300 and 0 < width < 400:
                rail_top = node_top if rail_top is None else min(rail_top, node_top)
                rail_h = height if rail_h is None else max(rail_h, height)
            # 竖屏底栏是并排窄钮，单颗宽度可以不到 400。认贴在屏幕底下的那一排。
            elif node_top > screen_h * 0.75 and node_bottom > screen_h * 0.85:
                bottom = min(bottom, node_top)
    if landscape and rail_top is not None and rail_h:
        # 横屏顶栏底边低于侧栏起点。这次日志顶栏底 687、侧栏第一项 606-852。
        top = max(top, rail_top + rail_h * 0.33)
    if bottom - top < 160:
        top = 0.0
        bottom = screen_h
    return top, bottom


def fits(top: float, bottom: float, lane_top: float, lane_bottom: float) -> bool:
    height = bottom - top
    lane_h = lane_bottom - lane_top
    if height <= 0 or lane_h <= 0:
        return False
    if height <= lane_h:
        return top >= lane_top and bottom <= lane_bottom
    return top <= lane_top and bottom >= lane_bottom


def node_ready(node: dict | None, lane_top: float, lane_bottom: float, min_h: float) -> bool:
    if node is None or node.get("tappable") is False:
        return False
    if (node.get("state") or {}).get("visible") == "covered":
        return False
    top = float(node.get("top") or 0)
    bottom = float(node.get("bottom") or 0)
    if bottom - top < min_h:
        return False
    return fits(top, bottom, lane_top, lane_bottom)


def short_viewport_ready(node: dict | None, screen_h: float, min_h: float) -> bool:
    """矮视口接受露出大半、中心还在屏内的卡片。"""
    if node is None or node.get("tappable") is False:
        return False
    if (node.get("state") or {}).get("visible") == "covered":
        return False
    top = float(node.get("top") or 0)
    bottom = float(node.get("bottom") or 0)
    height = bottom - top
    if height < min_h:
        return False
    visible = min(bottom, screen_h) - max(top, 0.0)
    if visible < height * 0.5:
        return False
    center = (top + bottom) / 2.0
    return 0.0 <= center <= screen_h


def scroll_hint(center: float, lane_top: float, lane_bottom: float) -> str:
    return "UP" if center < (lane_top + lane_bottom) / 2.0 else "DOWN"


def pick_long_article(root: pathlib.Path, long_txt: pathlib.Path, screen_w: float, screen_h: float) -> None:
    table = {}
    for line in long_txt.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        size, url = line.split("\t", 1)
        table[url] = int(size)
    screen = latest_screen(root)
    lane_top, lane_bottom = lane_of(screen, screen_w, screen_h)
    best = None
    seen = None
    for node in screen:
        node_id = str(node.get("id") or "")
        if not node_id.startswith("article.card."):
            continue
        url = node_id[len("article.card.") :]
        size = table.get(url, 0)
        if not size:
            continue
        top = float(node.get("top") or 0)
        bottom = float(node.get("bottom") or 0)
        center = (top + bottom) / 2.0
        if seen is None or size > seen[0]:
            seen = (size, center, top, bottom)
        ready = (
            short_viewport_ready(node, screen_h, 80)
            if screen_w > screen_h
            else node_ready(node, lane_top, lane_bottom, 80)
        )
        if ready and (best is None or size > best[0]):
            best = (size, url)
    if best:
        print(f"OPEN\t{best[1]}\t0")
        print(f"长文 {best[0]} 字，空档 {lane_top:.0f}-{lane_bottom:.0f}", file=sys.stderr)
        return
    if seen is None:
        print("DOWN\t\t1")
        return
    direction = scroll_hint(seen[1], lane_top, lane_bottom)
    lane_h = max(lane_bottom - lane_top, 1.0)
    # 卡已经在屏上，只是还没铺进空档。整页甩会跳过能打开的那一小段。
    if seen[3] > lane_bottom:
        need = seen[3] - lane_bottom
    elif seen[2] < lane_top:
        need = lane_top - seen[2]
    else:
        need = abs(seen[1] - (lane_top + lane_bottom) / 2.0)
    fraction = min(1.0, max(0.18, need / lane_h))
    print(f"{direction}\t\t{fraction:.2f}")
    print(
        f"长文还没铺进空档 {lane_top:.0f}-{lane_bottom:.0f}，卡 {seen[2]:.0f}-{seen[3]:.0f}",
        file=sys.stderr,
    )


def pick_heap_more(root: pathlib.Path, heaps_txt: pathlib.Path, screen_w: float, screen_h: float) -> None:
    counts = {}
    for line in heaps_txt.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        size, heap_id = line.split("\t", 1)
        counts[heap_id] = int(size)
    screen = latest_screen(root)
    lane_top, lane_bottom = lane_of(screen, screen_w, screen_h)
    by_id = {str(node.get("id") or ""): node for node in screen}
    best_more = None
    best_seen = None
    for heap_id, size in counts.items():
        if size < 8:
            continue
        more = by_id.get(f"home.heap.more.{heap_id}")
        title = by_id.get(f"home.heap.title.{heap_id}")
        if node_ready(more, lane_top, lane_bottom, 48) and (best_more is None or size > best_more[0]):
            best_more = (size, heap_id)
        seen = more or title
        if seen is not None and (best_seen is None or size > best_seen[0]):
            top = float(seen.get("top") or 0)
            bottom = float(seen.get("bottom") or 0)
            best_seen = (size, heap_id, (top + bottom) / 2.0, top, bottom, more is not None)
    if best_more:
        print(f"MORE\t{best_more[1]}\t0")
        print(f"专题 {best_more[1]} {best_more[0]} 篇", file=sys.stderr)
        return
    if best_seen is None:
        print("DOWN\t\t1")
        return
    direction = "DOWN" if not best_seen[5] else scroll_hint(best_seen[2], lane_top, lane_bottom)
    lane_h = max(lane_bottom - lane_top, 1.0)
    if best_seen[5] and (best_seen[4] > lane_bottom or best_seen[3] < lane_top):
        need = best_seen[4] - lane_bottom if best_seen[4] > lane_bottom else lane_top - best_seen[3]
        fraction = min(1.0, max(0.18, need / lane_h))
    elif not best_seen[5]:
        # 只看见标题时整页甩会跳过下面那颗查看更多。
        fraction = 0.35
    else:
        fraction = 1.0
    print(f"{direction}\t{best_seen[1]}\t{fraction:.2f}")
    print(f"专题 {best_seen[1]} 的查看更多还没铺进空档", file=sys.stderr)


def main() -> None:
    if len(sys.argv) < 2:
        raise SystemExit("usage: baseline_walk_pick.py long|more ...")
    kind = sys.argv[1]
    if kind == "long":
        pick_long_article(pathlib.Path(sys.argv[2]), pathlib.Path(sys.argv[3]), float(sys.argv[4]), float(sys.argv[5]))
        return
    if kind == "more":
        pick_heap_more(pathlib.Path(sys.argv[2]), pathlib.Path(sys.argv[3]), float(sys.argv[4]), float(sys.argv[5]))
        return
    raise SystemExit(f"unknown pick {kind}")


if __name__ == "__main__":
    main()
