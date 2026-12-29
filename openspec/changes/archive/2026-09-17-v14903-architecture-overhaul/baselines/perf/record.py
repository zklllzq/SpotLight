#!/usr/bin/env python3
"""阶段 0 · 2.4：冷启动 / 首页滚动 jank / 开文章耗时。

仪器化 macrobenchmark 按真机铁律禁止。数字来源：
- 冷启动 TTID：`am start -W` 的 ThisTime / TotalTime / WaitTime
- 冷启动 TTFD：从 force-stop 后启动到 observe.ui 出现 article.card 的墙钟
- 滚动 jank / 开文耗时：官方 serial --run 各步 observe.runtime
禁止 pane-leftover / 清理数据；禁止换装本分支包。
"""
from __future__ import annotations

import json
import os
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
VERIFY_DIR = Path(os.environ["LSCTL_VERIFY_DIR"]).resolve() if os.environ.get("LSCTL_VERIFY_DIR") else None
SNAP = (VERIFY_DIR / "snapshots") if VERIFY_DIR else HERE / "snapshots"
OUT = (VERIFY_DIR / "compare.json") if VERIFY_DIR else HERE / "baseline.json"
PKG = "com.xmankevin.lightspot.debug"
ACTIVITY = f"{PKG}/com.xmankevin.lightspot.MainActivity"
FORBIDDEN_SERIAL = {"pane-leftover", "pane-then-open"}
ALLOWED_SERIAL = {"scroll-home", "article-open-pin"}
ALLOWED = {"ping", "observe.ui", "observe.env", "how", "serial"}


def repo_root() -> Path:
    for p in [HERE, *HERE.parents]:
        if (p / "scripts" / "lsctl").is_file() and (p / "app").is_dir():
            return p
    raise SystemExit("找不到仓库根")


REPO = repo_root()
LSCTL = REPO / "scripts" / "lsctl"
SESSION_ROOT = (VERIFY_DIR / "cli-session") if VERIFY_DIR else HERE / "cli-session"


def run(cmd: list[str], timeout: int = 180, env: dict | None = None) -> tuple[int, str]:
    p = subprocess.run(
        cmd,
        cwd=REPO,
        capture_output=True,
        text=True,
        timeout=timeout,
        env=env,
    )
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def lsctl_env() -> dict:
    env = os.environ.copy()
    env["LSCTL_SESSION_ROOT"] = str(SESSION_ROOT)
    return env


def parse_json_objects(raw: str) -> list[dict]:
    decoder = json.JSONDecoder()
    found: list[dict] = []
    i = 0
    while i < len(raw):
        if raw[i] == "{":
            try:
                obj, end = decoder.raw_decode(raw, i)
            except json.JSONDecodeError:
                i += 1
                continue
            if isinstance(obj, dict):
                found.append(obj)
            i = end
            continue
        i += 1
    return found


def parse_payload(raw: str) -> dict:
    found = parse_json_objects(raw)
    for obj in reversed(found):
        if "command" in obj or "guide" in obj or "steps" in obj:
            return obj
    return found[-1] if found else {"ok": False, "reason": "无 JSON"}


def ui_of(payload: dict) -> dict:
    return (payload.get("observe") or {}).get("ui") or {}


def runtime_of(payload: dict) -> dict:
    return (payload.get("observe") or {}).get("runtime") or {}


def env_of(payload: dict) -> dict:
    return (payload.get("observe") or {}).get("env") or {}


def outcome_of(payload: dict) -> str:
    cmd = payload.get("command") or {}
    if isinstance(cmd, dict) and cmd.get("outcome"):
        return str(cmd["outcome"])
    if payload.get("ok") is False:
        return "FAILURE"
    steps = payload.get("steps")
    if isinstance(steps, list) and steps:
        bad = [s for s in steps if str(s.get("outcome")) not in ("SUCCESS", "")]
        if bad:
            return str(bad[0].get("outcome") or "FAILURE")
        if payload.get("stopped"):
            return str((payload.get("stopped") or {}).get("outcome") or "FAILURE")
        if payload.get("ok") is True:
            return "SUCCESS"
    return "SUCCESS"


def lsctl(args: list[str], timeout: int = 240) -> dict:
    name = args[0]
    if name not in ALLOWED:
        raise SystemExit(f"不在白名单: {name}")
    if name == "serial" and "--id" in args:
        sid = args[args.index("--id") + 1]
        if sid in FORBIDDEN_SERIAL:
            raise SystemExit(f"禁止套餐 {sid}")
        if sid not in ALLOWED_SERIAL:
            raise SystemExit(f"2.4 只用 {ALLOWED_SERIAL}，不用 {sid}")
    rc, raw = run([str(LSCTL), *args], timeout=timeout, env=lsctl_env())
    payload = parse_payload(raw)
    payload["_rc"] = rc
    payload["_args"] = args
    return payload


def must_success(payload: dict, where: str) -> None:
    out = outcome_of(payload)
    if out != "SUCCESS":
        raise SystemExit(
            f"{where} 失败 outcome={out} reason={(payload.get('command') or {}).get('reason')} stopped={payload.get('stopped')}"
        )


def save(name: str, payload: dict) -> None:
    SNAP.mkdir(parents=True, exist_ok=True)
    ui = ui_of(payload)
    slim = {
        "args": payload.get("_args"),
        "outcome": outcome_of(payload),
        "route": ui.get("route"),
        "left": ui.get("left"),
        "right": ui.get("right"),
        "leftover": ui.get("leftover"),
        "hitLayer": ui.get("hitLayer"),
        "hitCount": ui.get("hitCount"),
        "hits": ui.get("hits") or [],
        "runtime": runtime_of(payload),
        "env": env_of(payload),
        "serial_steps": payload.get("steps"),
        "stopped": payload.get("stopped"),
        "session": payload.get("session"),
    }
    blob = f"{ui.get('route')}|{ui.get('left')}|{ui.get('right')}"
    if "data_cleanup" in blob:
        raise SystemExit(f"误入清理数据 {blob}")
    (SNAP / f"{name}.json").write_text(json.dumps(slim, ensure_ascii=False, indent=2), encoding="utf-8")
    print(
        json.dumps(
            {
                "save": name,
                "outcome": slim["outcome"],
                "route": slim["route"],
                "left": slim["left"],
                "right": slim["right"],
                "wallClockMs": (slim["runtime"] or {}).get("wallClockMs"),
                "jankCount": (slim["runtime"] or {}).get("jankCount"),
                "glass": (slim["runtime"] or {}).get("glass"),
            },
            ensure_ascii=False,
        )
    )


def parse_start_w(out: str) -> dict:
    keys: dict = {"LaunchState": None}
    for line in out.splitlines():
        s = line.strip()
        if s.startswith("LaunchState:"):
            keys["LaunchState"] = s.split(":", 1)[1].strip()
        for k in ("ThisTime", "TotalTime", "WaitTime"):
            if s.startswith(k + ":"):
                try:
                    keys[k] = int(s.split(":", 1)[1].strip())
                except ValueError:
                    keys[k] = s.split(":", 1)[1].strip()
    keys["raw"] = out[-2000:]
    return keys


def package_meta() -> dict:
    raw = run(["adb", "shell", "dumpsys", "package", PKG], 30)[1]
    version = ""
    updated = ""
    code = ""
    for line in raw.splitlines():
        s = line.strip()
        if s.startswith("versionName="):
            version = s.split("=", 1)[1]
        if s.startswith("versionCode="):
            code = s.split("=", 1)[1].split()[0]
        if s.startswith("lastUpdateTime="):
            updated = s.split("=", 1)[1]
    meta = {
        "package": PKG,
        "versionName": version,
        "versionCode": code,
        "lastUpdateTime": updated,
        "ok": "1.4.9.02" in version and updated.startswith("2026-09-15 12:20:38"),
        "verifyOnly": bool(VERIFY_DIR),
    }
    if VERIFY_DIR:
        if "1.4.9.02" not in version:
            raise SystemExit(f"组 10 对照仍须 14902 包名版本（未到 11.1）: {meta}")
        meta["ok"] = True
        return meta
    if not meta["ok"]:
        raise SystemExit(f"不是切分支前 1.4.9.02 安装: {meta}")
    return meta


def session_new_commands(before: set[str]) -> list[Path]:
    current = SESSION_ROOT / ".current-session"
    if not current.is_file():
        return []
    session = Path(current.read_text(encoding="utf-8").strip())
    cmds = session / "commands"
    if not cmds.is_dir():
        return []
    return sorted([p for p in cmds.iterdir() if p.is_dir() and p.name not in before], key=lambda p: p.name)


def command_names() -> set[str]:
    current = SESSION_ROOT / ".current-session"
    if not current.is_file():
        return set()
    session = Path(current.read_text(encoding="utf-8").strip())
    cmds = session / "commands"
    if not cmds.is_dir():
        return set()
    return {p.name for p in cmds.iterdir() if p.is_dir()}


def metrics_from_dirs(dirs: list[Path], want: str) -> list[dict]:
    rows = []
    for d in dirs:
        if want not in d.name:
            continue
        obs_path = d / "observe.json"
        if not obs_path.is_file():
            continue
        obs = json.loads(obs_path.read_text(encoding="utf-8"))
        ui = obs.get("ui") or {}
        rt = obs.get("runtime") or {}
        rows.append(
            {
                "dir": d.name,
                "route": ui.get("route"),
                "left": ui.get("left"),
                "right": ui.get("right"),
                "leftover": ui.get("leftover"),
                "hitLayer": ui.get("hitLayer"),
                "wallClockMs": rt.get("wallClockMs"),
                "jankCount": rt.get("jankCount"),
                "glass": rt.get("glass"),
                "warm": rt.get("warm"),
            }
        )
    return rows


def wait_ping(deadline: float) -> dict:
    last = None
    while time.time() < deadline:
        last = lsctl(["ping"])
        if outcome_of(last) == "SUCCESS":
            return last
        time.sleep(1.0)
    raise SystemExit(f"冷启动后 ping 未 SUCCESS last={last}")


def wait_feed(deadline: float) -> dict:
    last = None
    while time.time() < deadline:
        last = lsctl(["observe.ui"])
        ui = ui_of(last)
        hits = [str(h) for h in (ui.get("hits") or [])]
        if ui.get("left") == "news" and any(h.startswith("article.card.") for h in hits):
            return last
        time.sleep(0.8)
    raise SystemExit(f"等到不了资讯卡 last={ui_of(last or {})}")


def lock_portrait() -> None:
    run(["adb", "shell", "settings", "put", "system", "accelerometer_rotation", "0"], 20)
    run(["adb", "shell", "settings", "put", "system", "user_rotation", "0"], 20)
    run(["adb", "shell", "wm", "user-rotation", "lock", "0"], 20)
    time.sleep(1.0)


def unlock_rotation() -> None:
    run(["adb", "shell", "wm", "user-rotation", "free"], 20)
    run(["adb", "shell", "settings", "put", "system", "accelerometer_rotation", "1"], 20)


def main() -> int:
    SNAP.mkdir(parents=True, exist_ok=True)
    SESSION_ROOT.mkdir(parents=True, exist_ok=True)
    meta = package_meta()
    (SNAP / "package.json").write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8")
    lock_portrait()

    t0 = time.time()
    run(["adb", "shell", "am", "force-stop", PKG], 20)
    time.sleep(1.0)
    rc, start_out = run(["adb", "shell", "am", "start", "-W", "-n", ACTIVITY], 60)
    t_displayed = time.time()
    cold = parse_start_w(start_out)
    if rc != 0:
        raise SystemExit(f"am start -W 失败 rc={rc} {start_out[-500:]}")

    ping = wait_ping(t_displayed + 25)
    t_ping = time.time()
    save("01-cold-ping", ping)
    feed = wait_feed(t_displayed + 35)
    t_feed = time.time()
    save("02-cold-feed", feed)
    envp = lsctl(["observe.env"])
    save("03-observe-env", envp)

    how_s = lsctl(["serial", "--id", "scroll-home"])
    save("04-how-scroll-home", how_s)
    before_scroll = command_names()
    scroll = lsctl(["serial", "--id", "scroll-home", "--run"], timeout=240)
    must_success(scroll, "scroll-home")
    save("05-scroll-home", scroll)
    scroll_dirs = session_new_commands(before_scroll)
    scroll_metrics = metrics_from_dirs(scroll_dirs, "list.scroll.home")
    (SNAP / "05-scroll-home-steps.json").write_text(
        json.dumps(scroll_metrics, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    if len(scroll_metrics) < 3:
        raise SystemExit(f"滚动步数不够: {scroll_metrics}")
    if any((r.get("glass") not in (None, "PRESENT") and r.get("glass") != "PRESENT") for r in scroll_metrics):
        raise SystemExit(f"滚动时玻璃不是 PRESENT: {scroll_metrics}")

    how_a = lsctl(["serial", "--id", "article-open-pin"])
    save("06-how-article-open-pin", how_a)
    before_art = command_names()
    article = lsctl(["serial", "--id", "article-open-pin", "--run"], timeout=240)
    must_success(article, "article-open-pin")
    save("07-article-open-pin", article)
    art_dirs = session_new_commands(before_art)
    open_metrics = metrics_from_dirs(art_dirs, "article.open")
    close_metrics = metrics_from_dirs(art_dirs, "article.close")
    (SNAP / "07-article-open-steps.json").write_text(
        json.dumps({"open": open_metrics, "close": close_metrics}, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    if not open_metrics:
        raise SystemExit("套餐没有采到 article.open 的 observe")
    opened = open_metrics[-1]
    if opened.get("right") != "article" and opened.get("left") != "article":
        raise SystemExit(f"开文后不像文章 {opened}")
    if opened.get("glass") not in (None, "PRESENT"):
        raise SystemExit(f"开文玻璃不是 PRESENT {opened}")

    final = lsctl(["observe.ui"])
    save("08-final", final)
    if ui_of(final).get("left") != "news":
        raise SystemExit("收尾不是资讯")

    janks = [int(r.get("jankCount") or 0) for r in scroll_metrics]
    walls = [int(r.get("wallClockMs") or 0) for r in scroll_metrics]
    open_ms = int(opened.get("wallClockMs") or 0)
    baseline = {
        "ok": True,
        "id": "perf",
        "source": "am start -W + lsctl serial --run（禁止仪器化 macrobenchmark）",
        "package": meta,
        "threshold": {
            "regressUnfit": ">5%",
            "compare": "后续阶段用同一套 lsctl + am start -W 对照本文件数字",
        },
        "coldStart": {
            "launchState": cold.get("LaunchState"),
            "thisTimeMs": cold.get("ThisTime"),
            "totalTimeMs": cold.get("TotalTime"),
            "waitTimeMs": cold.get("WaitTime"),
            "ttidProxyMs": cold.get("ThisTime") or cold.get("TotalTime"),
            "ttfdProxyMs": int((t_feed - t0) * 1000),
            "amStartReturnedMs": int((t_displayed - t0) * 1000),
            "pingSuccessMs": int((t_ping - t0) * 1000),
            "envColdStartFlag": env_of(envp).get("coldStart"),
            "feedRoute": ui_of(feed).get("route"),
            "feedLeft": ui_of(feed).get("left"),
            "glass": runtime_of(feed).get("glass"),
            "amStartW": {k: v for k, v in cold.items() if k != "raw"},
        },
        "homeScroll": {
            "recipe": "scroll-home",
            "steps": scroll_metrics,
            "jankCountSum": sum(janks),
            "jankCountMax": max(janks) if janks else 0,
            "wallClockMsSum": sum(walls),
            "wallClockMsMax": max(walls) if walls else 0,
        },
        "openArticle": {
            "recipe": "article-open-pin",
            "wallClockMs": open_ms,
            "jankCount": opened.get("jankCount"),
            "glass": opened.get("glass"),
            "right": opened.get("right"),
            "close": close_metrics,
        },
        "sessionRoot": str(SESSION_ROOT),
        "note": "TTID 对应 am start -W ThisTime/TotalTime；TTFD 对应启动到资讯卡可见。滚动/开文是命令墙钟与掉帧，不是 Macrobenchmark FrameTiming。",
    }
    OUT.write_text(json.dumps(baseline, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({k: baseline[k] for k in ("ok", "coldStart", "homeScroll", "openArticle") if k != "homeScroll"}, ensure_ascii=False, indent=2))
    print(json.dumps({"homeScroll": {k: baseline["homeScroll"][k] for k in ("jankCountSum", "jankCountMax", "wallClockMsSum", "wallClockMsMax")}}, ensure_ascii=False))
    print(json.dumps({"path": str(OUT)}, ensure_ascii=False))
    unlock_rotation()
    return 0


if __name__ == "__main__":
    code: int | str | None = 1
    try:
        code = main()
    except SystemExit as e:
        if isinstance(e.code, str) and e.code:
            print(e.code, file=sys.stderr)
            code = 1
        elif isinstance(e.code, int):
            code = e.code
        else:
            code = 0
    finally:
        try:
            unlock_rotation()
        except Exception:
            pass
    raise SystemExit(code)
