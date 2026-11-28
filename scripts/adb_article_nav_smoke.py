#!/usr/bin/env python3
"""
LightSpot 非仪器化 adb 冒烟：debug 冷启 -> **按 Compose testTag/resource-id `feed_item` 点进正文**
 -> 校验出现 `article_screen` / `article_detail_body` -> BACK。

与本工程 MainActivity 中 `testTagsAsResourceId = true` + HomeFeed `testTag(\"feed_item\")` 对齐。
"""
from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET


def adb(serial: str | None, *args: str, check: bool = True, timeout: float | None = 90.0) -> subprocess.CompletedProcess[str]:
    cmd = ["adb", *(["-s", serial] if serial else []), *args]
    return subprocess.run(cmd, check=check, capture_output=True, text=True, timeout=timeout)


def adb_devices() -> list[str]:
    p = adb(None, "devices")
    serials = []
    for line in p.stdout.strip().splitlines()[1:]:
        line = line.strip()
        if "\tdevice" not in line:
            continue
        serials.append(line.split("\t", 1)[0].strip())
    return serials


def get_wm_size(serial: str | None) -> tuple[int, int]:
    p = adb(serial, "shell", "wm", "size", check=False).stdout
    m = re.search(r"Physical size:\s*(\d+)x(\d+)", p) or re.search(r"(\d+)x(\d+)", p)
    if m:
        return int(m.group(1)), int(m.group(2))
    return 1080, 2340


def dump_ui_xml(serial: str | None) -> str | None:
    remote = "/sdcard/lightspot_uidump.xml"
    fd, tmp = tempfile.mkstemp(suffix=".xml")
    os.close(fd)
    try:
        # 先试传统 uiautomator（部分 OEM 无 cmd uiautomator 服务，避免拉到陈旧文件）
        adb(serial, "shell", f"uiautomator dump {remote}", check=False)
        r = adb(serial, "pull", remote, tmp, check=False)
        if r.returncode != 0 or not os.path.exists(tmp):
            adb(serial, "shell", f"cmd uiautomator dump {remote}", check=False)
            r = adb(serial, "pull", remote, tmp, check=False)
        if r.returncode != 0:
            return None
        with open(tmp, encoding="utf-8", errors="replace") as f:
            data = f.read()
        if not data.strip().startswith("<?xml") or "</hierarchy>" not in data:
            return None
        return data
    finally:
        try:
            os.unlink(tmp)
        except OSError:
            pass


def bounds_center(bounds: str) -> tuple[int, int, int, int, int]:
    nums = list(map(int, re.findall(r"\d+", bounds)))
    if len(nums) != 4:
        raise ValueError(bounds)
    l, t, r, b = nums
    cx, cy = (l + r) // 2, (t + b) // 2
    return l, t, r, b, cx, cy


def parse_bounds(bounds: str) -> tuple[int, int, int, int]:
    nums = list(map(int, re.findall(r"\d+", bounds)))
    if len(nums) != 4:
        raise ValueError(bounds)
    return nums[0], nums[1], nums[2], nums[3]


def feed_row_tap_xy(l: int, t: int, r: int, b: int, sw: int) -> tuple[int, int]:
    """
    Compose 卡片上 feed_item 容器常为 clickable=false；整卡几何中心往往落在空白/底部，点按无效。
    真机验证：应点在标题行附近（约卡高 18%～22% 处）且 x 略偏右以避开左侧缩略图。
    cx 钳位：避免落入 ColorOS/OPlus 等设备左右边缘返回手势区（否则会 startBackNavigation、抢触点）。
    """
    w, h = r - l, b - t
    # y：标题带（避免 (t+b)/2 落在卡下半无效区）
    off_y = int(h * 0.20)
    off_y = max(48, min(off_y, min(220, h // 2)))
    cy = t + off_y
    # x：约 0.62w 对齐标题列（示例卡缩略约至 x≈462）
    cx = l + int(w * 0.62)
    edge_px = max(int(sw * 0.065), 96)
    cx = max(edge_px, min(cx, sw - 1 - edge_px))
    return cx, cy


def collect_feed_item_taps(xml_text: str, sw: int, sh: int) -> list[tuple[int, int, int, str]]:
    """
    从 hierarchy 中取 resource-id 含 feed_item 的节点，返回 (cy, cx, area, reason)，按从上到下排序。
    cx/cy 使用 feed_row_tap_xy，而非几何中心。
    """
    tree = ET.fromstring(xml_text)
    bottom_guard = int(sh * 0.93)
    out: list[tuple[int, int, int, str]] = []

    for el in tree.iter():
        rid = el.attrib.get("resource-id") or ""
        if "feed_item" not in rid:
            continue
        bs = el.attrib.get("bounds")
        if not bs:
            continue
        try:
            l, t, r, b = parse_bounds(bs)
            cx, cy = feed_row_tap_xy(l, t, r, b, sw)
        except ValueError:
            continue
        if cy >= bottom_guard:
            continue
        area = max(1, (r - l) * (b - t))
        if area < 400:
            continue
        out.append((cy, cx, area, f"{rid}|title_band"))

    out.sort(key=lambda z: z[0])
    return out


def is_article_shell_visible(xml_text: str) -> bool:
    if "article_screen" in xml_text or "article_detail_body" in xml_text:
        return True
    tree = ET.fromstring(xml_text)
    for el in tree.iter():
        rid = el.attrib.get("resource-id") or ""
        if "article_screen" in rid or "article_detail_body" in rid:
            return True
    return False


def scroll_feed(serial: str | None, sw: int, sh: int) -> None:
    """略向上滑，露出下方列表条目。"""
    x = sw // 2
    y1 = int(sh * 0.72)
    y2 = int(sh * 0.38)
    adb(serial, "shell", "input", "swipe", str(x), str(y1), str(x), str(y2), "320", check=False)


def run_smoke(
    serial: str | None,
    pkg: str,
    wait_after_launch: float,
    wait_after_tap_confirm: float,
    dry_run: bool,
    max_attempts: int,
) -> int:
    if not adb_devices():
        print("adb: 无已连接设备", file=sys.stderr)
        return 2

    sw, sh = get_wm_size(serial)
    print(f"display ~ {sw}x{sh}")

    adb(serial, "shell", f"am force-stop {pkg}", check=False)
    time.sleep(0.6)
    adb(serial, "shell", f"monkey -p {pkg} -c android.intent.category.LAUNCHER 1", check=False)
    time.sleep(wait_after_launch)

    dump0 = dump_ui_xml(serial)
    if dump0:
        taps0 = collect_feed_item_taps(dump0, sw, sh)
        if not taps0 and "feed_item" not in dump0:
            # 可能被引导层盖住：单次 BACK + 再等一会
            print("未发现 feed_item，尝试 BACK 收起浮层后再抓…")
            adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK", check=False)
            time.sleep(1.2)

    opened = False
    tap_plan: list[tuple[int, int, str]] = []

    for round_idx in range(3):
        dump = dump_ui_xml(serial)
        if not dump:
            print("uiautomator dump 失败", file=sys.stderr)
            return 6

        items = collect_feed_item_taps(dump, sw, sh)
        if items:
            # items: (cy, cx, area, rid)
            tap_plan = [(x[1], x[0], x[3]) for x in items[:max_attempts]]
            print(f"[round {round_idx}] resource-id*=feed_item: {len(items)} nodes, tries={len(tap_plan)}")
        else:
            # 仍无列表：兜底点击（最后手段）
            tap_plan = [(sw // 2, int(sh * 0.36), "fallback_coords")]
            print(f"[round {round_idx}] 无 feed_item 节点，使用兜底坐标 tap")

        for cx, cy, reason in tap_plan:
            print(f"trial tap ({cx},{cy}) — {reason[:80]}")
            if dry_run:
                continue
            adb(serial, "shell", "input", "tap", str(cx), str(cy), check=False)
            time.sleep(wait_after_tap_confirm)
            ver = dump_ui_xml(serial)
            if ver and is_article_shell_visible(ver):
                print("检测到 article_screen / article_detail_body，已进入正文")
                opened = True
                break
            print("  未检测到文章页，重试下一个点或滚动…")

        if opened or dry_run:
            break
        scroll_feed(serial, sw, sh)
        time.sleep(1.0)

    if dry_run:
        print("dry-run: 未执行 BACK")
        return 0

    if not opened:
        print("失败：多次 tap/swipe 后仍未出现 article_screen", file=sys.stderr)
        adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK", check=False)
        return 5

    time.sleep(0.5)
    adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK", check=False)
    time.sleep(0.45)
    print("已 BACK，冒烟结束 (文章曾打开)")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="adb：按 feed_item 打开文章并验证")
    ap.add_argument("-s", "--serial")
    ap.add_argument("-p", "--package", default="com.xmankevin.lightspot.debug")
    ap.add_argument("--wait-after-launch", type=float, default=7.0, help="等首页 LazyColumn/inbox 结出 feed_item")
    ap.add_argument(
        "--wait-after-tap-confirm",
        type=float,
        default=3.5,
        help="每次 tap 后等待再 dump 校验 article_screen（秒）",
    )
    ap.add_argument("--max-taps-per-round", type=int, default=4)
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    return run_smoke(
        args.serial,
        args.package,
        args.wait_after_launch,
        args.wait_after_tap_confirm,
        args.dry_run,
        args.max_taps_per_round,
    )


if __name__ == "__main__":
    raise SystemExit(main())
