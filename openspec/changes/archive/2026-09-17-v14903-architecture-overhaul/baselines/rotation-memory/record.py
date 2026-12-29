#!/usr/bin/env python3
"""旋转与记忆基线。只发白名单命令；每步核对 observe；禁止清理数据。"""
from __future__ import annotations

import json
import os
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
VERIFY_DIR = Path(os.environ["LSCTL_VERIFY_DIR"]).resolve() if os.environ.get("LSCTL_VERIFY_DIR") else None
OUT = (VERIFY_DIR / "snapshots") if VERIFY_DIR else HERE / "snapshots"


def repo_root() -> Path:
    for p in [HERE, *HERE.parents]:
        if (p / "scripts" / "lsctl").is_file() and (p / "app").is_dir():
            return p
    raise SystemExit("找不到仓库根")


REPO = repo_root()
LSCTL = REPO / "scripts" / "lsctl"
PKG = "com.xmankevin.lightspot.debug"
FORBIDDEN = {
    "nav.settings.data_cleanup",
    "data.cleanup.confirm",
    "data.cleanup.feed",
    "data.cleanup.mmap",
    "data.cleanup.vector",
    "data.cleanup.auto_mmap",
    "data.cleanup.deploy",
    "data.cleanup.inference_history",
    "data.cleanup.translation",
    "data.cleanup.not_interested_vector",
}
ALLOWED = {
    "ping",
    "observe.ui",
    "observe.env",
    "how",
    "serial",
    "nav.tab.home",
    "nav.tab.settings",
    "nav.tab.podcast",
    "nav.settings.back",
    "nav.settings.rss",
    "article.open",
    "article.close",
    "list.scroll.home",
    "list.scroll.article",
}


def run(cmd: list[str], timeout: int = 240) -> tuple[int, str]:
    p = subprocess.run(cmd, cwd=REPO, capture_output=True, text=True, timeout=timeout)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def parse_command_payload(raw: str) -> dict:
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
    for obj in reversed(found):
        if "command" in obj or "guide" in obj or "steps" in obj:
            return obj
    return found[-1] if found else {"ok": False, "reason": "无 JSON"}


def ui_of(payload: dict) -> dict:
    obs = payload.get("observe") or {}
    return obs.get("ui") or {}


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
        if payload.get("ok") is True:
            return "SUCCESS"
        if payload.get("stopped"):
            return str((payload.get("stopped") or {}).get("outcome") or "FAILURE")
    return "SUCCESS"


def lsctl(args: list[str]) -> dict:
    name = args[0]
    if name in FORBIDDEN or any(a in FORBIDDEN for a in args):
        raise SystemExit(f"禁止发令: {args}")
    if name not in ALLOWED:
        raise SystemExit(f"不在白名单: {name}")
    if name == "serial" and "--id" in args:
        sid = args[args.index("--id") + 1]
        if sid in {"pane-leftover", "pane-then-open"}:
            raise SystemExit(f"禁止套餐 {sid}（会进清理数据）")
    rc, raw = run([str(LSCTL), *args])
    payload = parse_command_payload(raw)
    payload["_rc"] = rc
    payload["_args"] = args
    return payload


def save(name: str, payload: dict) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    ui = ui_of(payload)
    slim = {
        "args": payload.get("_args"),
        "outcome": outcome_of(payload),
        "arrived": (payload.get("command") or {}).get("arrived"),
        "reason": (payload.get("command") or {}).get("reason"),
        "route": ui.get("route"),
        "left": ui.get("left"),
        "right": ui.get("right"),
        "leftover": ui.get("leftover"),
        "hitLayer": ui.get("hitLayer"),
        "hitCount": ui.get("hitCount"),
        "hits": ui.get("hits") or [],
        "runtime": (payload.get("observe") or {}).get("runtime"),
        "env": (payload.get("observe") or {}).get("env"),
        "serial_steps": payload.get("steps"),
        "stopped": payload.get("stopped"),
    }
    blob = f"{ui.get('route')}|{ui.get('left')}|{ui.get('right')}"
    if "data_cleanup" in blob:
        raise SystemExit(f"误入清理数据 {blob}")
    (OUT / f"{name}.json").write_text(json.dumps(slim, ensure_ascii=False, indent=2), encoding="utf-8")
    print(
        json.dumps(
            {
                "save": name,
                **{
                    k: slim[k]
                    for k in ("outcome", "route", "left", "right", "leftover", "hitLayer")
                },
            },
            ensure_ascii=False,
        )
    )


def must_success(payload: dict, where: str) -> None:
    out = outcome_of(payload)
    if out not in {"SUCCESS"}:
        raise SystemExit(
            f"{where} 失败 outcome={out} reason={(payload.get('command') or {}).get('reason')} stopped={payload.get('stopped')}"
        )


def pick_article(hits: list) -> str | None:
    for hit in hits:
        s = str(hit)
        if s.startswith("article.card."):
            url = s[len("article.card.") :]
            if url:
                return url
    return None


def rotate(to: str) -> None:
    value = "1" if to == "landscape" else "0"
    run(["adb", "shell", "settings", "put", "system", "accelerometer_rotation", "0"])
    run(["adb", "shell", "settings", "put", "system", "user_rotation", value])
    run(["adb", "shell", "wm", "user-rotation", "lock", value])
    time.sleep(3.5)


def hits_of(ui: dict) -> list[str]:
    return [str(h) for h in (ui.get("hits") or [])]


def on_news_feed(ui: dict) -> bool:
    hits = hits_of(ui)
    return ui.get("left") == "news" and any(
        h.startswith("article.card.") or h in {"home.search", "list.scroll.home", "list.top.home"}
        for h in hits
    )


def clear_hidden_child() -> dict:
    """竖屏可能把设置子页藏起来：路由仍有 sub，hits 却没有返回。只在横屏 hits 出现 back 时才收回。"""
    last = lsctl(["observe.ui"])
    ui = ui_of(last)
    route = str(ui.get("route") or "")
    sub_live = "sub=" in route and "sub=null" not in route
    if not sub_live:
        return last
    if "nav.settings.back" not in hits_of(ui):
        rotate("landscape")
        last = lsctl(["observe.ui"])
        save("00a-landscape-to-clear-sub", last)
        ui = ui_of(last)
    for _ in range(6):
        ui = ui_of(last)
        if "nav.settings.back" not in hits_of(ui):
            break
        must_success(lsctl(["nav.settings.back"]), "nav.settings.back 清子页")
        last = lsctl(["observe.ui"])
    rotate("portrait")
    last = lsctl(["observe.ui"])
    save("00b-after-clear-sub", last)
    return last


def go_home() -> dict:
    last = None
    for _ in range(8):
        last = lsctl(["observe.ui"])
        ui = ui_of(last)
        hits = hits_of(ui)
        leftover = bool(ui.get("leftover"))
        can_back = "nav.settings.back" in hits
        can_home = "nav.tab.home" in hits
        if leftover and can_back:
            must_success(lsctl(["nav.settings.back"]), "nav.settings.back leftover")
            continue
        if can_back and not on_news_feed(ui):
            must_success(lsctl(["nav.settings.back"]), "nav.settings.back")
            continue
        if on_news_feed(ui) and not leftover:
            return last
        if can_home and not on_news_feed(ui):
            must_success(lsctl(["nav.tab.home"]), "nav.tab.home")
            continue
        if on_news_feed(ui):
            return last
    raise SystemExit(
        f"回不到资讯首页 last={ui_of(last or {})} hits={hits_of(ui_of(last or {}))[:12]}"
    )


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    rc, pkg = run(["adb", "shell", "dumpsys", "package", PKG], timeout=30)
    version = ""
    updated = ""
    for line in pkg.splitlines():
        s = line.strip()
        if s.startswith("versionName="):
            version = s.split("=", 1)[1]
        if s.startswith("lastUpdateTime="):
            updated = s.split("=", 1)[1]
    # 基线模式（不设 LSCTL_VERIFY_DIR，直接写本目录 snapshots/）仍按 D3 强制 1.4.9.02，
    # 禁止把 2.3 基线换成 debug 新包。验证模式（输出到独立 LSCTL_VERIFY_DIR）接受当前安装，
    # 版本记进 package.json 供对照时判可比性。
    baseline_mode = VERIFY_DIR is None
    meta = {
        "versionName": version,
        "lastUpdateTime": updated,
        "mode": "baseline" if baseline_mode else "verify",
        "ok": ("1.4.9.02" in version) if baseline_mode else bool(version),
    }
    (OUT / "package.json").write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8")
    if not meta["ok"]:
        raise SystemExit(
            f"基线模式（D3）必须录在 1.4.9.02 安装上: {meta}"
            if baseline_mode
            else f"读不到 {PKG} 安装版本: {meta}"
        )

    rotate("portrait")
    ping = lsctl(["ping"])
    must_success(ping, "ping")
    save("00-ping", ping)
    clear_hidden_child()
    home = go_home()
    save("01-home", home)
    if ui_of(home).get("left") != "news":
        raise SystemExit("未停在资讯")
    home_route = str(ui_of(home).get("route") or "")
    if "sub=" in home_route and "sub=null" not in home_route:
        raise SystemExit(f"清子页后路由仍不是 sub=null: {home_route}")

    how = lsctl(["serial", "--id", "scroll-home"])
    save("02-how-scroll-home", how)
    scroll = lsctl(["serial", "--id", "scroll-home", "--run"])
    must_success(scroll, "scroll-home")
    save("03-scroll-home", scroll)
    after = lsctl(["observe.ui"])
    save("04-home-after-scroll", after)

    rotate("landscape")
    land = lsctl(["observe.ui"])
    save("05-home-landscape", land)
    rotate("portrait")
    port = lsctl(["observe.ui"])
    save("06-home-portrait", port)
    go_home()

    how_a = lsctl(["how", "--id", "article.open"])
    save("07-how-article-open", how_a)
    obs = lsctl(["observe.ui"])
    link = pick_article(ui_of(obs).get("hits") or [])
    if not link:
        raise SystemExit("首页 hits 没有 article.card，停，不换卡")
    opened = lsctl(["article.open", "--link", link])
    must_success(opened, "article.open")
    ui = ui_of(opened)
    hits = ui.get("hits") or []
    on_article = (
        ui.get("left") == "article"
        or ui.get("right") == "article"
        or any(
            str(h).startswith("list.scroll.article") or str(h).startswith("article.close")
            for h in hits
        )
    )
    if not on_article:
        raise SystemExit(
            f"开文后不像文章页 route={ui.get('route')} left={ui.get('left')} right={ui.get('right')}"
        )
    save("08-article-open", opened)

    rotate("landscape")
    a_land = lsctl(["observe.ui"])
    save("09-article-landscape", a_land)
    how_s = lsctl(["how", "--id", "list.scroll.article"])
    save("10-how-scroll-article", how_s)
    scrolled = lsctl(["list.scroll.article"])
    must_success(scrolled, "list.scroll.article")
    save("11-article-scrolled", scrolled)
    rotate("portrait")
    a_port = lsctl(["observe.ui"])
    save("12-article-portrait", a_port)
    closed = lsctl(["article.close"])
    must_success(closed, "article.close")
    save("13-article-close", closed)
    go_home()
    save("14-home-after-article", lsctl(["observe.ui"]))

    how_set = lsctl(["how", "--id", "nav.tab.settings"])
    save("15-how-settings", how_set)
    settings = lsctl(["nav.tab.settings"])
    must_success(settings, "nav.tab.settings")
    sui = ui_of(settings)
    if not str(sui.get("route") or "").startswith("tab=2") and "settings" not in str(sui.get("left")):
        raise SystemExit(f"没到设置主列表 {sui}")
    save("16-settings-main", settings)

    how_rss = lsctl(["how", "--id", "nav.settings.rss"])
    save("17-how-rss", how_rss)
    rss = lsctl(["nav.settings.rss"])
    must_success(rss, "nav.settings.rss")
    rui = ui_of(rss)
    if "rss" not in str(rui.get("route")) and rui.get("left") != "rss" and rui.get("right") != "rss":
        raise SystemExit(f"没到 RSS 子页 {rui}")
    save("18-settings-rss", rss)

    rotate("landscape")
    rss_l = lsctl(["observe.ui"])
    save("19-rss-landscape", rss_l)
    leftover_cmd = lsctl(["nav.tab.home"])
    must_success(leftover_cmd, "nav.tab.home leftover")
    save("20-leftover", leftover_cmd)
    rotate("portrait")
    left_p = lsctl(["observe.ui"])
    save("21-leftover-portrait", left_p)
    go_home()
    save("22-home-after-leftover", lsctl(["observe.ui"]))

    how_p = lsctl(["how", "--id", "nav.tab.podcast"])
    save("23-how-podcast", how_p)
    pod = lsctl(["nav.tab.podcast"])
    must_success(pod, "nav.tab.podcast")
    save("24-podcast", pod)
    rotate("landscape")
    save("25-podcast-landscape", lsctl(["observe.ui"]))
    rotate("portrait")
    save("26-podcast-portrait", lsctl(["observe.ui"]))
    home2 = lsctl(["nav.tab.home"])
    must_success(home2, "final home")
    save("27-final-home", home2)
    go_home()
    final = lsctl(["observe.ui"])
    save("28-final-home-verified", final)
    if ui_of(final).get("left") != "news":
        raise SystemExit("收尾不是资讯")

    rotate("portrait")
    run(["adb", "shell", "settings", "put", "system", "accelerometer_rotation", "1"])
    summary = {
        "ok": True,
        "id": "rotation-memory",
        "package": meta,
        "note": "未用 pane-leftover/pane-then-open（会进清理数据）。设置 L2 用 RSS。长任务用了 scroll-home --run。开文/关文/甩正文是目录已有命令。",
    }
    (OUT / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    code = 1
    try:
        code = main()
    except SystemExit as e:
        if isinstance(e.code, str) and e.code:
            print(e.code, file=sys.stderr)
            code = 1
        elif isinstance(e.code, int):
            code = e.code
        else:
            code = 0 if e.code in (0, None) else 1
    finally:
        try:
            rotate("portrait")
            run(["adb", "shell", "settings", "put", "system", "accelerometer_rotation", "1"])
        except Exception:
            pass
    raise SystemExit(code)
