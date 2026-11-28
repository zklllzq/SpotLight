#!/usr/bin/env python3
"""lsctl 本机说明书。help / collect 不连套接字；和 CliAgentGuide 同一套说法。
serial --run 在本机按套餐逐步调 lsctl，不把 --run 打进套接字。"""
from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
LSCTL = Path(__file__).resolve().parent / "lsctl"
HOST_PY = Path(__file__).resolve().parent / "lsctl-session.py"
ROOT = Path(os.environ.get("LSCTL_SESSION_ROOT") or (REPO_ROOT / "cli-sessions")).expanduser()
CURRENT = ROOT / ".current-session"
LATEST_HTML = ROOT / "latest.html"
LATEST_HTML_ZH = ROOT / "最新.html"

STOP_OUTCOMES = {
    "FAILURE",
    "INTERRUPTED",
    "MISSING_CONTENT",
    "WARM_TIMEOUT",
    "UNAVAILABLE",
}
SKIP_FAVORITE = (
    "ithome.com/1/000/346.htm",
    "ithome.com/1/000/344.htm",
    "ithome.com/1/000/517.htm",
)

HELP = {
    "invoke": "./scripts/lsctl",
    "package": "com.xmankevin.lightspot.debug",
    "read": "先 command.outcome，再 observe，再 host 文件。观察空不是点失败。",
    "look": [
        "本机：./scripts/lsctl help、./scripts/lsctl collect",
        "设备说明书：./scripts/lsctl handbook / catalog / how --id <命令> / serial",
        "一条怎么调：./scripts/lsctl how --id <命令>",
        "长任务：./scripts/lsctl serial --id <场景> --run，不要现编步骤",
    ],
    "architecture": [
        "lsctl → CliRuntime.dispatch → CliDispatchRules → CliGestureAdapters → CliUserPath / CliUserGesture",
        "到达后真手指。目录 CliProductSurface → CliCatalog。面 CliPaneModel left/right/leftover。没有 journey.*。",
        "连发用 serial --run，一条一条发。未 session end 前同一会话。本机落盘 lsctl-session.py → cli-sessions/。",
    ],
    "rules": [
        "只走仓库 scripts/lsctl，默认包 com.xmankevin.lightspot.debug。正式包没有通道。",
        "目录没有 journey.*。跨页套餐用 serial --id <场景> --run，不要现编步骤，中间不要读屏再想。",
        "横竖同一命令 id。不要另发明令。不确定先 how --id。",
        "已经在目标面不要再点当前 TAB/侧栏项。同 TAB 子页回主列表走 nav.settings.back。",
        "横屏看 observe.ui.left / right / leftover。指定 --link 只开这一篇。",
        "套餐里的 $HIT_ARTICLE / $HIT_GALLERY 由 --run 从 hits 填。不要改成 example.com。",
        "弹窗走 dialog.dismiss / dialog.confirm。缺卡回缺少真实内容，不要注入、不要 animateScrollBy。",
        "--run 逐步真手指，不跳动画/settle。中途 FAILURE/INTERRUPTED/MISSING_CONTENT 停。",
        "破坏性命令必须 --confirm。",
        "档位只许 --forced 0/1/2。",
        "先看 command.outcome，再看 observe，再看 host 文件。",
        "禁止 --uid、--pid、首轮 -T、先瘦后补。",
    ],
    "common": [
        {"id": "ping", "invoke": "./scripts/lsctl ping"},
        {"id": "observe.ui", "invoke": "./scripts/lsctl observe.ui"},
        {"id": "observe.queue", "invoke": "./scripts/lsctl observe.queue"},
        {"id": "nav.tab.home", "invoke": "./scripts/lsctl nav.tab.home"},
        {"id": "nav.tab.settings", "invoke": "./scripts/lsctl nav.tab.settings"},
        {"id": "nav.settings.back", "invoke": "./scripts/lsctl nav.settings.back"},
        {"id": "nav.settings.data_cleanup", "invoke": "./scripts/lsctl nav.settings.data_cleanup"},
        {"id": "article.open", "invoke": "./scripts/lsctl article.open --link <hits>"},
        {"id": "article.close", "invoke": "./scripts/lsctl article.close"},
        {"id": "list.scroll.home", "invoke": "./scripts/lsctl list.scroll.home"},
        {"id": "list.scroll.article", "invoke": "./scripts/lsctl list.scroll.article"},
        {"id": "dialog.dismiss", "invoke": "./scripts/lsctl dialog.dismiss"},
        {"id": "dialog.confirm", "invoke": "./scripts/lsctl dialog.confirm"},
    ],
    "scenes": [
        "pane-leftover",
        "pane-then-open",
        "article-open-pin",
        "scroll-home",
        "scroll-article",
        "favorite-swipe",
        "article-menu-favorite",
        "article-menu-translate",
        "podcast-generate",
        "capability-favorite-on-device",
        "inference-filter-favorite",
        "hidden-tags",
        "home-insight-batch",
        "search-results-scroll",
        "gallery",
        "home-ai-heaps",
    ],
    "run": "./scripts/lsctl serial --id pane-leftover --run",
    "outcomes": {
        "SUCCESS": "手势已走完。再看 observe 与 host；观察没采全不是点失败。",
        "FAILURE": "没走完或参数不对。读 command.reason，不要重发同一条碰运气。",
        "UNAVAILABLE": "这台没有这项（功能门/大屏无直板机开关）。不是点失败。",
        "MISSING_CONTENT": "缺真实列表卡或面板条目。不要为找卡连甩十几页，也不要注入夹具。",
        "INTERRUPTED": "人手或来电打断。停，等用户。",
        "WARM_TIMEOUT": "首页未可点或页面逻辑未接上。先 ping，再看应用是否在前台。",
    },
    "observe": {
        "observe.ui.route": "tab / sub。横屏 hitLayer=rail 时底栏点的是侧栏，子页在右栏。",
        "observe.queue.timeline": "run=…;wait=…。入队后先看这里。",
        "observe.env.candybarPhone": "false=平板/折叠大屏，settings.more.candybar 会 UNAVAILABLE。",
        "observe.ui.leftover": "true=右栏残留设置子页。",
        "observe.ui.screen[].state.visible": "full=整块露出，partial=被顶栏/底栏压住一截，covered=完全压住。挑卡优先 full。",
        "host.inference": "本条抽出的端侧推理行。",
        "host.session": "本机会话目录。",
        "host.html": "cli-sessions/最新.html，每次都必须分段大白话+表头大白话（skill「总结 HTML」）",
    },
    "askDevice": {
        "handbook": "./scripts/lsctl handbook",
        "catalog": "./scripts/lsctl catalog",
        "how": "./scripts/lsctl how --id <命令>",
        "serial": "./scripts/lsctl serial  或  ./scripts/lsctl serial --id pane-leftover --run",
    },
    "hostOnly": {
        "help": "./scripts/lsctl help",
        "collect": "./scripts/lsctl collect",
        "session": "./scripts/lsctl session end|render|start",
        "run": "./scripts/lsctl serial --id <场景> --run",
    },
}


def collect_payload() -> dict:
    session = None
    if CURRENT.is_file():
        raw = CURRENT.read_text(encoding="utf-8").strip()
        if raw:
            session = Path(raw)
    shot = None
    if session and session.is_dir():
        commands = session / "commands"
        if commands.is_dir():
            dirs = sorted([p for p in commands.iterdir() if p.is_dir()])
            if dirs:
                last = dirs[-1]
                for name in ("screen-thumb.jpg", "screen.png"):
                    cand = last / name
                    if cand.is_file():
                        shot = str(cand)
                        break
    return {
        "sessionRoot": str(ROOT),
        "session": str(session) if session and session.is_dir() else None,
        "html": str(LATEST_HTML_ZH if LATEST_HTML_ZH.is_file() else LATEST_HTML),
        "logcat": str(session / "host-logcat.log") if session and session.is_dir() else None,
        "screenshot": shot,
        "rules": [
            "本机完整 log 是会话 host-logcat.log（adb logcat -v threadtime -b all）。",
            "禁止 --uid、--pid、首轮 -T、先瘦后补。",
            "设备 debug_session_logs 会话级缓存，握手不拉，禁止每步全量 cat。",
            "截图在 commandDir/screen-thumb.jpg。报告每次都必须分段大白话+意图说明、表头停在哪一页/毛玻璃还在不在（skill「总结 HTML」）。",
            "长任务 ./scripts/lsctl serial --id <场景> --run，不要现编。",
        ],
    }


def stamp(response_file: Path, session: Path, command_dir: Path) -> dict:
    raw = {}
    if response_file.is_file():
        try:
            raw = json.loads(response_file.read_text(encoding="utf-8"))
        except Exception:
            raw = {"raw": response_file.read_text(encoding="utf-8")[:2000]}
    if not isinstance(raw, dict):
        raw = {"raw": raw}
    shot = None
    for name in ("screen-thumb.jpg", "screen.png"):
        cand = command_dir / name
        if cand.is_file() and cand.stat().st_size > 0:
            shot = str(cand)
            break
    inference = []
    infer_path = command_dir / "inference.json"
    if infer_path.is_file():
        try:
            loaded = json.loads(infer_path.read_text(encoding="utf-8"))
            if isinstance(loaded, list):
                inference = loaded
        except Exception:
            inference = []
    raw["host"] = {
        "session": str(session),
        "commandDir": str(command_dir),
        "logcat": str(session / "host-logcat.log"),
        "deviceLogs": str(command_dir / "device-debug-session-logs"),
        "screenshot": shot,
        "html": str(LATEST_HTML_ZH),
        "inference": inference,
        "read": "先 command.outcome，再 observe，再 host 文件。观察空不是点失败。端侧推理看 host.inference。",
    }
    return raw


def parse_lsctl_json(text: str) -> dict | None:
    blob = (text or "").strip()
    if not blob:
        return None
    decoder = json.JSONDecoder()
    try:
        obj, _ = decoder.raw_decode(blob)
        if isinstance(obj, dict):
            return obj
    except json.JSONDecodeError:
        pass
    best = None
    for i, ch in enumerate(blob):
        if ch != "{":
            continue
        try:
            obj, _ = decoder.raw_decode(blob, i)
        except json.JSONDecodeError:
            continue
        if not isinstance(obj, dict):
            continue
        if "command" in obj or "guide" in obj or "ok" in obj:
            return obj
        if best is None:
            best = obj
    return best


def current_session() -> Path | None:
    if not CURRENT.is_file():
        return None
    raw = CURRENT.read_text(encoding="utf-8").strip()
    if not raw:
        return None
    path = Path(raw)
    return path if path.is_dir() else None


def latest_hits(session: Path | None) -> list[str]:
    if session is None or not session.is_dir():
        return []
    commands = session / "commands"
    if not commands.is_dir():
        return []
    dirs = sorted([p for p in commands.iterdir() if p.is_dir()])
    for folder in reversed(dirs):
        try:
            observe = json.loads((folder / "observe.json").read_text(encoding="utf-8"))
        except Exception:
            continue
        if not isinstance(observe, dict):
            continue
        hits = (observe.get("ui") or {}).get("hits")
        if isinstance(hits, list) and hits:
            return [str(h) for h in hits]
    return []


def pick_article(hits: list[str], skip_fav: bool) -> str | None:
    skip = SKIP_FAVORITE if skip_fav else ()
    for hit in hits:
        if not hit.startswith("article.card."):
            continue
        url = hit[len("article.card.") :]
        if not url or any(token in url for token in skip):
            continue
        return url
    return None


def pick_gallery(hits: list[str]) -> str | None:
    for hit in hits:
        if not hit.startswith("article.gallery.open."):
            continue
        url = hit[len("article.gallery.open.") :]
        if url:
            return url
    return None


def fill_args(args: dict, hits: list[str], skip_fav: bool) -> dict:
    out = dict(args)
    for key, value in list(out.items()):
        if value == "$HIT_ARTICLE":
            url = pick_article(hits, skip_fav)
            if url:
                out[key] = url
        elif value == "$HIT_GALLERY":
            url = pick_gallery(hits)
            if url:
                out[key] = url
            else:
                del out[key]
    return out


def lsctl_run(args: list[str], env: dict) -> tuple[int, dict | None, str]:
    proc = subprocess.run(
        [str(LSCTL), *args],
        capture_output=True,
        text=True,
        env=env,
    )
    payload = parse_lsctl_json(proc.stdout or "")
    return proc.returncode, payload, proc.stdout or ""


def outcome_of(payload: dict | None) -> tuple[str, str]:
    command = (payload or {}).get("command") or {}
    if not isinstance(command, dict):
        return "", ""
    return str(command.get("outcome") or ""), str(command.get("reason") or "")


def render_session() -> None:
    subprocess.run(
        [sys.executable, str(HOST_PY), "render"],
        capture_output=True,
        text=True,
        env={k: v for k, v in os.environ.items() if k != "LSCTL_DEFER_HTML"},
    )


def run_serial(recipe_id: str) -> None:
    if not recipe_id:
        print(json.dumps({"ok": False, "reason": "serial --run 须带 --id 场景名"}, ensure_ascii=False))
        sys.exit(2)
    env = os.environ.copy()
    env["LSCTL_DEFER_HTML"] = "1"
    results: list[dict] = []
    stopped = None
    try:
        _rc, payload, raw = lsctl_run(["serial", "--id", recipe_id], env)
        guide = (payload or {}).get("guide") or {}
        if not isinstance(guide, dict):
            guide = {}
        steps = guide.get("steps") or []
        if not guide.get("ok") or not isinstance(steps, list) or not steps:
            print(
                json.dumps(
                    {
                        "ok": False,
                        "id": recipe_id,
                        "reason": guide.get("reason") or "拉不到套餐步骤",
                        "raw": (raw or "")[:800],
                    },
                    ensure_ascii=False,
                )
            )
            sys.exit(1)
        skip_fav = "favorite" in recipe_id
        for step in steps:
            if not isinstance(step, dict):
                continue
            sid = str(step.get("id") or "")
            args = dict(step.get("args") or {})
            if any(str(value).startswith("$") for value in args.values()):
                hits = latest_hits(current_session())
                args = fill_args(args, hits, skip_fav)
                if any(str(value) == "$HIT_ARTICLE" for value in args.values()):
                    lsctl_run(["observe.ui"], env)
                    hits = latest_hits(current_session())
                    args = fill_args(args, hits, skip_fav)
                if any(str(value) == "$HIT_ARTICLE" for value in args.values()):
                    stopped = {
                        "at": sid,
                        "outcome": "MISSING_CONTENT",
                        "reason": "hits 里没有可用文章卡，未现编链接",
                    }
                    results.append({"id": sid, **stopped})
                    break
                args = {k: v for k, v in args.items() if not str(v).startswith("$")}
            argv = [sid]
            for key, value in args.items():
                if str(value).strip() == "":
                    continue
                argv += [f"--{key}", str(value)]
            rc, payload, _raw = lsctl_run(argv, env)
            outcome, reason = outcome_of(payload)
            if not outcome and rc != 0:
                outcome = "FAILURE"
            row = {"id": sid, "outcome": outcome, "reason": reason}
            results.append(row)
            if outcome in STOP_OUTCOMES or (rc != 0 and outcome != "SUCCESS"):
                stopped = {"at": sid, "outcome": outcome or "FAILURE", "reason": reason}
                break
    finally:
        render_session()
    session = current_session()
    summary = {
        "ok": stopped is None,
        "id": recipe_id,
        "run": f"./scripts/lsctl serial --id {recipe_id} --run",
        "steps": results,
        "stopped": stopped,
        "session": str(session) if session else None,
        "html": str(LATEST_HTML_ZH),
        "read": "逐步真手指，未跳动画。看 steps[].outcome，详情在 host.session。",
    }
    print(json.dumps(summary, ensure_ascii=False))
    sys.exit(0 if stopped is None else 1)


def main() -> None:
    parser = argparse.ArgumentParser(description="lsctl agent 本机说明")
    sub = parser.add_subparsers(dest="action", required=True)
    sub.add_parser("help").set_defaults(func=lambda _: print(json.dumps(HELP, ensure_ascii=False)))
    sub.add_parser("collect").set_defaults(
        func=lambda _: print(json.dumps(collect_payload(), ensure_ascii=False))
    )
    st = sub.add_parser("stamp")
    st.add_argument("--response-file", required=True)
    st.add_argument("--session", required=True)
    st.add_argument("--command-dir", required=True)
    st.set_defaults(func=lambda a: print(json.dumps(
        stamp(Path(a.response_file), Path(a.session), Path(a.command_dir)),
        ensure_ascii=False,
    )))
    rs = sub.add_parser("run-serial")
    rs.add_argument("--id", required=True)
    rs.set_defaults(func=lambda a: run_serial(a.id))
    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
