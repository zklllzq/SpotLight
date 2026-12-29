#!/usr/bin/env python3
"""杀进程五项恢复。只发白名单命令；禁止清理数据；禁止 force-stop。"""
from __future__ import annotations

import json
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE / "snapshots"
PKG = "com.xmankevin.lightspot.debug"
FORBIDDEN = {
    "nav.settings.data_cleanup",
    "data.cleanup.confirm",
    "pane-leftover",
    "pane-then-open",
}


def repo_root() -> Path:
    for p in [HERE, *HERE.parents]:
        if (p / "scripts" / "lsctl").is_file() and (p / "app").is_dir():
            return p
    raise SystemExit("找不到仓库根")


REPO = repo_root()
LSCTL = REPO / "scripts" / "lsctl"


def run(cmd: list[str], timeout: int = 120) -> subprocess.CompletedProcess[str]:
    return subprocess.run(cmd, cwd=REPO, text=True, capture_output=True, timeout=timeout)


def lsctl(args: list[str]) -> dict:
    for a in args:
        if a in FORBIDDEN:
            raise SystemExit(f"禁止命令: {a}")
    proc = run([str(LSCTL), *args], 180)
    text = (proc.stdout or "") + (proc.stderr or "")
    try:
        data = json.loads(proc.stdout)
    except json.JSONDecodeError:
        data = {"ok": False, "raw": text[-4000:]}
    return data


def adb(args: list[str], timeout: int = 30) -> str:
    proc = run(["adb", *args], timeout)
    return (proc.stdout or "") + (proc.stderr or "")


def main() -> int:
    devices = adb(["devices"])
    if "device" not in devices.splitlines()[-1] and "\tdevice" not in devices:
        if "\tdevice" not in devices:
            print("没有已连接设备，杀进程验证未跑")
            print(devices)
            return 2
    OUT.mkdir(parents=True, exist_ok=True)
    steps = []
    for args in (
        ["ping"],
        ["how", "--id", "nav.settings.rss"],
        ["nav.tab.settings"],
        ["nav.settings.rss"],
        ["how", "--id", "list.scroll.rss"],
        ["list.scroll.rss"],
        ["observe.ui"],
    ):
        data = lsctl(args)
        steps.append({"args": args, "ok": data.get("ok", data.get("success"))})
        (OUT / f"{len(steps):02d}-{args[0]}.json").write_text(
            json.dumps(data, ensure_ascii=False, indent=2)[:500000],
            encoding="utf-8",
        )
        if args[0] not in {"how", "ping"} and data.get("ok") is False:
            print("失败", args, data)
            return 1
    before = steps[-1]
    adb(["shell", "input", "keyevent", "KEYCODE_HOME"])
    time.sleep(2.0)
    pid = adb(["shell", "pidof", PKG]).strip().split()
    pid = pid[0] if pid else ""
    if pid:
        # ColorOS 上 am kill 经常不杀；run-as 同 UID kill -9 才会进程死亡且保留任务。
        adb(["shell", "run-as", PKG, "kill", "-9", pid])
    time.sleep(1.2)
    adb(
        [
            "shell",
            "monkey",
            "-p",
            PKG,
            "-c",
            "android.intent.category.LAUNCHER",
            "1",
        ]
    )
    time.sleep(6.0)
    ping = lsctl(["ping"])
    after = lsctl(["observe.ui"])
    (OUT / "after-kill.json").write_text(
        json.dumps({"ping": ping, "observe": after}, ensure_ascii=False, indent=2)[:500000],
        encoding="utf-8",
    )
    summary = {
        "before": before,
        "afterRoute": after.get("route") or after.get("observe", {}).get("route"),
        "ping": ping,
    }
    (OUT / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False, indent=2)[:4000])
    return 0


if __name__ == "__main__":
    sys.exit(main())
