#!/usr/bin/env python3
"""光点 CLI 测试：期间把 log/采集落到仓库 cli-sessions/，结束后写单文件 HTML。"""
from __future__ import annotations

import argparse
import json
import os
import re
import signal
import subprocess
import sys
from datetime import datetime
from pathlib import Path

_SCRIPTS = Path(__file__).resolve().parent
if str(_SCRIPTS) not in sys.path:
    sys.path.insert(0, str(_SCRIPTS))

from lsctl_report import build_session_html, clip

REPO_ROOT = Path(__file__).resolve().parent.parent
ROOT = Path(os.environ.get("LSCTL_SESSION_ROOT") or (REPO_ROOT / "cli-sessions")).expanduser()
CURRENT = ROOT / ".current-session"
LATEST_HTML = ROOT / "latest.html"
LATEST_HTML_ZH = ROOT / "最新.html"
PACKAGE_DEFAULT = os.environ.get("LSCTL_PACKAGE", "com.xmankevin.lightspot.debug")
INFER_MARKERS = (
    "InferenceTaskCoordinator",
    "LlmTaskRouter",
    "InferencePerf",
    "OnDeviceTaskQueue",
    "lightspot_mnn_jni",
    "MnnNative",
    "runSilentAutoSummary",
    "generateWithTimeout",
    "taskEnqueued",
    "lease_granted",
    "finishForegroundWork",
    "generateFavorite",
)


def now_stamp() -> str:
    return datetime.now().strftime("%Y%m%d-%H%M%S")


def read_json(path: Path, default):
    if not path.is_file():
        return default
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return default


def write_json(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def session_dir_from_current() -> Path | None:
    if not CURRENT.is_file():
        return None
    raw = CURRENT.read_text(encoding="utf-8").strip()
    if not raw:
        return None
    path = Path(raw)
    if not path.is_dir():
        return None
    meta = read_json(path / "session.json", {})
    ended = meta.get("endedAt")
    if ended:
        return None
    return path


def create_session() -> Path:
    ROOT.mkdir(parents=True, exist_ok=True)
    path = ROOT / f"session-{now_stamp()}"
    path.mkdir(parents=True, exist_ok=True)
    (path / "commands").mkdir(exist_ok=True)
    write_json(
        path / "session.json",
        {
            "id": path.name,
            "startedAt": datetime.now().isoformat(timespec="seconds"),
            "endedAt": None,
            "package": os.environ.get("LSCTL_PACKAGE", PACKAGE_DEFAULT),
            "commands": [],
        },
    )
    CURRENT.write_text(str(path) + "\n", encoding="utf-8")
    return path


def ensure_session() -> Path:
    forced = os.environ.get("LSCTL_SESSION")
    if forced:
        path = Path(forced)
        path.mkdir(parents=True, exist_ok=True)
        (path / "commands").mkdir(exist_ok=True)
        if not (path / "session.json").is_file():
            write_json(
                path / "session.json",
                {
                    "id": path.name,
                    "startedAt": datetime.now().isoformat(timespec="seconds"),
                    "endedAt": None,
                    "package": PACKAGE_DEFAULT,
                    "commands": [],
                },
            )
        CURRENT.write_text(str(path) + "\n", encoding="utf-8")
        return path
    existing = session_dir_from_current()
    return existing if existing is not None else create_session()


def logcat_pid_file(session: Path) -> Path:
    return session / "logcat.pid"


def start_logcat(session: Path) -> None:
    pid_path = logcat_pid_file(session)
    if pid_path.is_file():
        try:
            pid = int(pid_path.read_text(encoding="utf-8").strip())
            os.kill(pid, 0)
            return
        except Exception:
            pid_path.unlink(missing_ok=True)
    log_path = session / "host-logcat.log"
    proc = subprocess.Popen(
        ["adb", "logcat", "-v", "threadtime", "-b", "all"],
        stdout=open(log_path, "ab"),
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    pid_path.write_text(str(proc.pid) + "\n", encoding="utf-8")


def stop_logcat(session: Path) -> None:
    pid_path = logcat_pid_file(session)
    if not pid_path.is_file():
        return
    try:
        pid = int(pid_path.read_text(encoding="utf-8").strip())
        os.kill(pid, signal.SIGTERM)
    except Exception:
        pass
    pid_path.unlink(missing_ok=True)


DEVICE_LOG_PULL_LIMIT = 8
DEVICE_LOG_RECAT_NEWEST = 2
GUIDE_CMDS = {"handbook", "catalog", "how", "serial"}


def pull_device_logs(session: Path, package: str, dest: Path) -> None:
    dest.mkdir(parents=True, exist_ok=True)
    cache = session / "device-log-cache"
    cache.mkdir(parents=True, exist_ok=True)
    listing = subprocess.run(
        ["adb", "shell", "run-as", package, "ls", "-t", "files/debug_session_logs"],
        capture_output=True,
        text=True,
    )
    if listing.returncode != 0:
        listing = subprocess.run(
            ["adb", "shell", "run-as", package, "ls", "files/debug_session_logs"],
            capture_output=True,
            text=True,
        )
    if listing.returncode != 0:
        (dest / "pull-error.txt").write_text(
            (listing.stderr or listing.stdout or "run-as 列目录失败") + "\n",
            encoding="utf-8",
        )
        return
    names: list[str] = []
    for raw in listing.stdout.splitlines():
        name = raw.strip()
        if not name or "/" in name or name in {".", ".."}:
            continue
        if name.endswith(".log"):
            names.append(name)
    names = names[:DEVICE_LOG_PULL_LIMIT]
    for index, name in enumerate(names):
        cached = cache / name
        recat = (
            index < DEVICE_LOG_RECAT_NEWEST
            or not cached.is_file()
            or cached.stat().st_size == 0
        )
        if recat:
            cat = subprocess.run(
                ["adb", "shell", "run-as", package, "cat", f"files/debug_session_logs/{name}"],
                capture_output=True,
            )
            if cat.returncode == 0 and cat.stdout:
                cached.write_bytes(cat.stdout)
        if cached.is_file() and cached.stat().st_size > 0:
            (dest / name).write_bytes(cached.read_bytes())


def next_command_dir(session: Path, cmd: str) -> Path:
    existing = sorted((session / "commands").glob("[0-9][0-9][0-9]-*"))
    n = len(existing) + 1
    safe = "".join(ch if ch.isalnum() or ch in "._-" else "_" for ch in cmd)[:64] or "cmd"
    path = session / "commands" / f"{n:03d}-{safe}"
    path.mkdir(parents=True, exist_ok=True)
    return path


def html_escape(text: str) -> str:
    return (
        str(text).replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )


def outcome_of(resp: dict) -> tuple[str, str]:
    command = resp.get("command") or {}
    if isinstance(command, dict):
        return str(command.get("outcome") or ""), str(command.get("reason") or "")
    return "", ""


def capture_screenshot(cmd_dir: Path) -> Path | None:
    raw = cmd_dir / "screen.png"
    shot = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True)
    if shot.returncode != 0 or not shot.stdout or len(shot.stdout) < 200:
        return None
    raw.write_bytes(shot.stdout)
    thumb = cmd_dir / "screen-thumb.jpg"
    resize = subprocess.run(
        ["sips", "-s", "format", "jpeg", "-Z", "720", str(raw), "--out", str(thumb)],
        capture_output=True,
    )
    if resize.returncode == 0 and thumb.is_file() and thumb.stat().st_size > 0:
        return thumb
    return raw if raw.is_file() else None


def data_uri(path: Path | None) -> str:
    if path is None or not path.is_file():
        return ""
    raw = path.read_bytes()
    if not raw:
        return ""
    mime = "image/jpeg" if path.suffix.lower() in {".jpg", ".jpeg"} else "image/png"
    import base64
    return f"data:{mime};base64,{base64.b64encode(raw).decode('ascii')}"


def find_screenshot(cmd_dir: Path) -> Path | None:
    for name in ("screen-thumb.jpg", "screen.png"):
        candidate = cmd_dir / name
        if candidate.is_file() and candidate.stat().st_size > 0:
            return candidate
    return None


def load_observe(cmd_dir: Path, resp: dict | None = None) -> dict:
    if (cmd_dir / "observe.json").is_file():
        return read_json(cmd_dir / "observe.json", {})
    if resp:
        return resp.get("observe") or {}
    raw = read_json(cmd_dir / "response.json", {})
    return raw.get("observe") or {}


def observe_fields(observe: dict) -> dict:
    ui = observe.get("ui") or {}
    logs = observe.get("logs") or {}
    persist = observe.get("persist") or {}
    runtime = observe.get("runtime") or {}
    env = observe.get("env") or {}
    queue = observe.get("queue") or {}
    hits = ui.get("hits")
    if isinstance(hits, list):
        hit_text = ", ".join(str(h) for h in hits[:16])
        hit_count = ui.get("hitCount") or len(hits)
    else:
        hit_text = str(hits or ui.get("summary") or "")
        hit_count = ui.get("hitCount") or (len(hit_text.split(",")) if hit_text else 0)
    return {
        "route": str(ui.get("route") or ""),
        "hits": hit_text,
        "hitCount": hit_count,
        "hitLayer": str(ui.get("hitLayer") or "—"),
        "left": str(ui.get("left") or "—"),
        "right": str(ui.get("right") or "—"),
        "leftover": ui.get("leftover"),
        "visible": ui.get("visible"),
        "logsComplete": logs.get("complete"),
        "logLines": logs.get("lineCount"),
        "persist": persist.get("summary") or ("已变" if persist.get("changed") else "未变"),
        "glass": runtime.get("glass") or "—",
        "wallMs": runtime.get("wallClockMs"),
        "jank": runtime.get("jankCount"),
        "queue": queue.get("timeline") or "—",
        "inference": observe.get("inference") or [],
        "env": "前台" if env.get("processForeground") else ("锁屏" if env.get("keyguardLocked") else "后台/未知"),
    }


def parse_task_tokens(timeline: str) -> list[str]:
    return re.findall(r"\b[0-9a-f]{8}\b", timeline or "")


_TOKEN_RE = re.compile(r"\b[0-9a-f]{8}\b")
_HOST_INFER_INDEX: dict[str, dict[str, list[str]]] = {}


def read_recent_lines(path: Path, max_bytes: int = 1_500_000) -> list[str]:
    try:
        size = path.stat().st_size
        with path.open("rb") as fh:
            if size > max_bytes:
                fh.seek(-max_bytes, 2)
            data = fh.read().decode("utf-8", errors="replace")
        return data.splitlines()
    except OSError:
        return []


def host_infer_by_token(host: Path) -> dict[str, list[str]]:
    key = str(host)
    cached = _HOST_INFER_INDEX.get(key)
    if cached is not None:
        return cached
    index: dict[str, list[str]] = {}
    try:
        with host.open("r", encoding="utf-8", errors="replace") as fh:
            for raw in fh:
                if not any(marker in raw for marker in INFER_MARKERS):
                    continue
                clipped = raw.rstrip()[:400]
                for token in set(_TOKEN_RE.findall(clipped)):
                    bucket = index.setdefault(token, [])
                    if clipped not in bucket:
                        bucket.append(clipped)
    except OSError:
        index = {}
    _HOST_INFER_INDEX[key] = index
    return index


def _dedupe_infer_lines(lines: list[str], picked: list[str], seen: set[str]) -> None:
    for line in lines:
        key = line[20:120] if len(line) > 120 else line
        if key in seen:
            continue
        seen.add(key)
        picked.append(line[:400])


def queue_is_on_device(timeline: str) -> bool:
    return "端侧" in (timeline or "")


def command_owns_inference(cmd: str) -> bool:
    name = (cmd or "").strip()
    return (
        name.startswith("home.favorite")
        or name.startswith("article.menu.favorite")
        or name.startswith("article.menu.translate")
        or name.startswith("ai.home.insight")
        or name == "podcast.generate"
        or name == "observe.queue"
    )


def extract_inference(session: Path, cmd_dir: Path, timeline: str, limit: int = 24) -> list[str]:
    if not queue_is_on_device(timeline):
        return []
    tokens = parse_task_tokens(timeline)
    picked: list[str] = []
    seen: set[str] = set()
    device = cmd_dir / "device-debug-session-logs"
    if device.is_dir():
        for path in sorted(device.glob("*.log"), key=lambda p: p.stat().st_mtime, reverse=True)[:2]:
            recent = read_recent_lines(path, max_bytes=2_000_000)
            if tokens:
                recent = [line for line in recent if any(token in line for token in tokens)]
            else:
                recent = [line for line in recent if any(marker in line for marker in INFER_MARKERS)]
            _dedupe_infer_lines(recent, picked, seen)
    host = session / "host-logcat.log"
    if host.is_file() and tokens:
        index = host_infer_by_token(host)
        for token in tokens:
            _dedupe_infer_lines(index.get(token, []), picked, seen)
    return picked[-limit:]


def load_inference(cmd_dir: Path, observe: dict, session: Path | None = None) -> list[str]:
    timeline = str(((observe.get("queue") or {}).get("timeline")) or "")
    if not queue_is_on_device(timeline):
        return []
    stored = observe.get("inference")
    if isinstance(stored, list) and stored:
        return [str(item) for item in stored]
    path = cmd_dir / "inference.json"
    if path.is_file():
        data = read_json(path, [])
        if isinstance(data, list) and data:
            return [str(item) for item in data]
    if session is None or not cmd_dir.is_dir():
        return []
    lines = extract_inference(session, cmd_dir, timeline)
    if lines:
        write_json(path, lines)
    return lines


INTENT_META = {
    "handshake": ("查说明书", "还没点屏幕：看通道、目录、套餐怎么调"),
    "navigate": ("换页", "点底栏或设置项。大屏要看左栏、右栏分别停在哪，右栏可能还留着上一页"),
    "article": ("打开或关掉文章", "指定这一篇打开；关掉后看右边回到哪"),
    "scroll": ("滑动列表", "连甩几页，看卡不卡、毛玻璃还在不在"),
    "inference": ("手机上跑模型", "只有排队里写了「端侧」才列出推理过程"),
    "home": ("首页上的操作", "刷新、筛选、搜索、收件箱"),
    "podcast": ("播客", "打开播客页或生成节目"),
    "overlay": ("弹窗或面板", "取消、确认、关掉挡住屏幕的浮层"),
    "observe": ("只看不点", "看当前屏幕或排队，没有手势"),
    "other": ("其它步骤", "没归进上面几类"),
}

# 跟 skill「总结 HTML」：每次写出都要过。禁止词写在这里，INTENT_META 里不得再用。
HTML_FORBIDDEN_TITLES = (
    "到达与面",
    "握手与说明书",
    "开文与关文",
    "面板与弹窗",
)
HTML_REQUIRED_TH = (
    "停在哪一页",
    "左栏",
    "右栏",
    "还留着旧页",
    "横屏栏还是底栏",
    "能点几处",
    "屏幕上能点到什么",
    "毛玻璃还在不在",
    "推理排队",
    "前台还是后台",
)
HTML_FORBIDDEN_TH = (
    "路由",
    "层",
    "可见命中",
    "玻璃",
    "排队",
    "环境",
)


def assert_html_copy(html: str) -> None:
    text = html or ""
    for bad in HTML_FORBIDDEN_TITLES:
        if bad in text:
            raise RuntimeError(f"CLI 总结 HTML 不得再用「{bad}」")
    if "<table" in text:
        for th in HTML_REQUIRED_TH:
            if f"<th>{th}</th>" not in text:
                raise RuntimeError(f"CLI 总结 HTML 缺表头「{th}」")
        for bad in HTML_FORBIDDEN_TH:
            if f"<th>{bad}</th>" in text:
                raise RuntimeError(f"CLI 总结 HTML 不得再用表头「{bad}」")
    if '<section class="intent"' in text and '<p class="lead">' not in text:
        raise RuntimeError("CLI 总结 HTML 每段须有意图说明")

SETTINGS_PAGE_PLAIN = {
    "data_cleanup": "进清理数据",
    "topic_classification": "进关注主题",
    "rss": "进 RSS 订阅",
    "read_later": "进稍后读",
    "inference_tasks": "进推理任务",
    "ai_capability_settings": "进能力页",
    "podcast_personalization": "进播客个性化",
    "more_settings": "进更多设置",
    "deepseek": "进端侧模型",
    "cloud_llm": "进云端模型",
    "my_ai_profile": "进我的习惯",
    "not_interested": "进不感兴趣",
    "watchlist": "进关注对象",
    "question_box": "进问题盒子",
    "brief_builder": "进简报",
    "permission_check": "进权限检查",
    "config_import_export": "进导入导出",
    "reading_insights": "进阅读洞察",
    "hdr": "进 HDR 设置",
    "live": "进实况设置",
}


def command_plain(cmd: str) -> str:
    name = (cmd or "").strip()
    exact = {
        "serial": "查看套餐",
        "how": "问一条怎么调",
        "handbook": "读说明书",
        "catalog": "列全部命令",
        "ping": "探通道",
        "nav.tab.home": "回到资讯",
        "nav.tab.settings": "进设置",
        "nav.tab.podcast": "进播客",
        "nav.settings.back": "设置里返回",
        "article.close": "关掉文章",
        "dialog.dismiss": "取消弹窗",
        "dialog.confirm": "确认弹窗",
        "panel.dismiss": "关掉面板",
        "settings.topic.custom.add": "添加自定义主题",
        "home.refresh": "下拉刷新",
        "podcast.generate": "生成播客",
    }
    if name in exact:
        return exact[name]
    if name.startswith("article.open"):
        return "打开一篇"
    if name.startswith("article.menu"):
        return "文章菜单"
    if name.startswith("list.scroll.home"):
        return "资讯列表往下甩"
    if name.startswith("list.scroll.article"):
        return "文章正文往下甩"
    if name.startswith("list.scroll."):
        return "列表往下甩"
    if name.startswith("home.favorite"):
        return "收藏"
    if name.startswith("nav.settings."):
        key = name.rsplit(".", 1)[-1]
        return SETTINGS_PAGE_PLAIN.get(key, "进设置子页")
    return ""


def cluster_heading(family: str, steps: list) -> tuple[str, str]:
    base, hint = INTENT_META.get(family, ("其它步骤", "没归进上面几类"))
    cmds = [str(item.get("cmd") or "") for item in steps]
    if family == "article":
        has_open = any(name.startswith("article.open") for name in cmds)
        has_close = any(name.startswith("article.close") for name in cmds)
        if has_open and has_close:
            return base, hint
    lead = next(
        (name for name in cmds if name and name not in {"serial", "how", "handbook", "catalog", "ping"}),
        cmds[0] if cmds else "",
    )
    extra = command_plain(lead)
    if extra and extra not in base:
        return f"{base} · {extra}", hint
    return base, hint


def command_intent_family(cmd: str) -> str | None:
    name = (cmd or "").strip()
    if name in {"ping", "how", "handbook", "catalog", "serial", "help", "collect"}:
        return "handshake"
    if name.startswith("observe."):
        return None
    if name.startswith("list.scroll.") or name.startswith("list.top."):
        return "scroll"
    if (
        name.startswith("home.favorite")
        or name.startswith("article.menu.favorite")
        or name.startswith("article.menu.translate")
        or name.startswith("ai.home.insight")
        or name.startswith("nav.settings.inference")
        or name.startswith("settings.inference")
        or name == "podcast.generate"
    ):
        return "inference"
    if name.startswith("article."):
        return "article"
    if name.startswith("podcast."):
        return "podcast"
    if name.startswith("panel.") or name.startswith("dialog."):
        return "overlay"
    if name.startswith("home."):
        return "home"
    if (
        name.startswith("nav.")
        or name.startswith("settings.")
        or name.startswith("ai.settings.")
        or name.startswith("data.cleanup.")
        or name.startswith("debug.")
    ):
        return "navigate"
    return "other"


def group_intent_clusters(commands: list) -> list[dict]:
    clusters: list[dict] = []
    for item in commands:
        fam = command_intent_family(str(item.get("cmd") or ""))
        if fam is None:
            if clusters:
                clusters[-1]["steps"].append(item)
            else:
                clusters.append({"family": "observe", "steps": [item]})
            continue
        if clusters and clusters[-1]["family"] == fam:
            clusters[-1]["steps"].append(item)
        else:
            clusters.append({"family": fam, "steps": [item]})
    out = []
    for i, cluster in enumerate(clusters, start=1):
        title, hint = cluster_heading(cluster["family"], cluster["steps"])
        out.append(
            {
                "id": f"intent-{i}",
                "index": i,
                "family": cluster["family"],
                "title": title,
                "hint": hint,
                "steps": cluster["steps"],
            }
        )
    return out


def as_number(value) -> float | None:
    if value is None or value == "" or value == "—":
        return None
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def svg_metric_chart(labels: list[str], janks: list[float | None], walls: list[float | None]) -> str:
    n = len(labels)
    if n == 0:
        return ""
    width = max(480, 68 * n + 56)
    height = 188
    pl, pr, pt, pb = 42, 16, 20, 44
    inner_w = width - pl - pr
    inner_h = height - pt - pb
    j_vals = [j for j in janks if j is not None]
    w_vals = [w for w in walls if w is not None]
    if not j_vals and not w_vals:
        return ""
    jmax = max(j_vals + [1.0])
    wmax = max(w_vals + [1.0])

    def x_at(i: int) -> float:
        if n == 1:
            return pl + inner_w / 2
        return pl + inner_w * i / (n - 1)

    def y_jank(j: float) -> float:
        return pt + inner_h * (1 - j / jmax)

    def y_wall(w: float) -> float:
        return pt + inner_h * (1 - w / wmax)

    bars = []
    bar_w = max(10.0, inner_w / max(n, 1) * 0.42)
    for i, j in enumerate(janks):
        if j is None:
            continue
        x = x_at(i) - bar_w / 2
        y = y_jank(j)
        bars.append(
            f'<rect x="{x:.1f}" y="{y:.1f}" width="{bar_w:.1f}" '
            f'height="{max(0.0, pt + inner_h - y):.1f}" rx="3" fill="var(--orange)" opacity=".88"/>'
        )
    pts = []
    dots = []
    for i, w in enumerate(walls):
        if w is None:
            continue
        px, py = x_at(i), y_wall(w)
        pts.append(f"{px:.1f},{py:.1f}")
        dots.append(f'<circle cx="{px:.1f}" cy="{py:.1f}" r="3.2" fill="var(--blue)"/>')
    line = ""
    if len(pts) >= 2:
        line = f'<polyline fill="none" stroke="var(--blue)" stroke-width="2.2" points="{" ".join(pts)}"/>'
    ticks = []
    for i, lab in enumerate(labels):
        ticks.append(
            f'<text x="{x_at(i):.1f}" y="{height - 14}" text-anchor="middle" class="chart-lab">'
            f"{html_escape(lab)}</text>"
        )
    axis = (
        f'<line x1="{pl}" y1="{pt}" x2="{pl}" y2="{pt + inner_h}" stroke="var(--sep)"/>'
        f'<line x1="{pl}" y1="{pt + inner_h}" x2="{width - pr}" y2="{pt + inner_h}" stroke="var(--sep)"/>'
        f'<text x="{pl}" y="{pt - 6}" class="chart-lab">掉帧 {int(jmax)}</text>'
        f'<text x="{width - pr}" y="{pt - 6}" text-anchor="end" class="chart-lab">耗时 {int(wmax)} ms</text>'
    )
    plot_w = max(420, min(width, 56 * n + 80))
    return (
        f'<div class="chart-wrap" style="--plot-w:{plot_w}px">'
        f'<svg class="chart" viewBox="0 0 {width} {height}" '
        f'preserveAspectRatio="xMinYMid meet" role="img" aria-label="掉帧与耗时">'
        f"{axis}{''.join(bars)}{line}{''.join(dots)}{''.join(ticks)}</svg></div>"
    )


def display_hit_layer(raw: str) -> str:
    name = (raw or "").strip()
    return {
        "rail": "横屏侧栏",
        "candybar": "底栏",
        "overlay": "浮层",
        "window": "窗口",
    }.get(name, name or "—")


def display_glass(raw: str) -> str:
    name = (raw or "").strip()
    return {
        "PRESENT": "还在",
        "NOT_YET_SAMPLED": "还没采到",
        "CLAIMED_SAMPLING_BUT_EMPTY": "没采全",
    }.get(name, name or "—")


def pane_track(steps: list[dict]) -> str:
    cells = []
    for step in steps:
        leftover = "还留着" if step.get("leftover") else ""
        cells.append(
            '<div class="pane-col">'
            f'<div class="pane-i">{html_escape(step.get("index", ""))}</div>'
            f'<div class="pane-l">{html_escape(step.get("left") or "—")}</div>'
            f'<div class="pane-r">{html_escape(step.get("right") or "—")}</div>'
            f'<div class="pane-lo">{html_escape(leftover or "—")}</div>'
            "</div>"
        )
    if not cells:
        return ""
    return (
        '<div class="pane-scroll" aria-label="左右栏变化">'
        '<div class="pane-head"><span></span><span>左栏</span><span>右栏</span><span>还留着旧页</span></div>'
        f'<div class="pane-track">{"".join(cells)}</div></div>'
    )


def outcome_label(outcome: str) -> tuple[str, str]:
    if outcome == "SUCCESS":
        return "成功", "ok"
    if outcome == "FAILURE":
        return "失败", "bad"
    if outcome:
        return outcome, "warn"
    return "未记", "muted"


def phone_figure(uri: str, caption: str, tall: bool = False) -> str:
    cls = "phone tall" if tall else "phone"
    cap = html_escape(caption)
    if uri:
        inner = (
            f'<button type="button" class="shot-open" data-caption="{cap}" '
            f'aria-label="放大查看 {cap}">'
            f'<img src="{uri}" alt="{cap}"/>'
            f"</button>"
        )
    else:
        inner = f'<div class="ph">{html_escape(caption or "无截图")}</div>'
    return (
        f'<figure class="{cls}"><div class="bezel">{inner}</div>'
        f"<figcaption>{cap}</figcaption></figure>"
    )


def enrich_step(session: Path, item: dict) -> dict:
    cmd_dir = Path(str(item.get("dir") or ""))
    observe = load_observe(cmd_dir) if cmd_dir.is_dir() else {}
    fields = observe_fields(observe)
    timeline = str(fields.get("queue") or "")
    infer: list[str] = []
    cmd_name = str(item.get("cmd") or "")
    if cmd_dir.is_dir() and queue_is_on_device(timeline) and command_owns_inference(cmd_name):
        infer = load_inference(cmd_dir, observe, session)
    label, tone = outcome_label(str(item.get("outcome") or ""))
    uri = data_uri(find_screenshot(cmd_dir) if cmd_dir.is_dir() else None)
    return {
        "index": item.get("index", ""),
        "cmd": item.get("cmd", ""),
        "outcome": item.get("outcome") or "",
        "reason": item.get("reason") or "",
        "label": label,
        "tone": tone,
        "route": str(item.get("route") or fields["route"] or "—"),
        "hits": str(item.get("hits") or fields["hits"] or "—"),
        "hitCount": fields["hitCount"],
        "hitLayer": fields["hitLayer"],
        "left": fields.get("left") or "—",
        "right": fields.get("right") or "—",
        "leftover": bool(fields.get("leftover")),
        "glass": fields["glass"],
        "wallMs": fields["wallMs"],
        "jank": fields["jank"],
        "queue": fields["queue"],
        "env": fields["env"],
        "persist": fields["persist"],
        "logs": f"{'齐' if fields['logsComplete'] else '未齐'} · {fields['logLines'] or 0}",
        "startedAt": item.get("startedAt") or "—",
        "finishedAt": item.get("finishedAt") or "—",
        "uri": uri,
        "inference": infer,
    }


def intent_table(steps: list[dict]) -> str:
    rows = []
    for step in steps:
        leftover = "还留着" if step.get("leftover") else "没有"
        wall = step.get("wallMs")
        wall_text = f"{wall} ms" if wall not in (None, "") else "—"
        jank = step.get("jank")
        jank_text = str(jank) if jank not in (None, "") else "—"
        hits = str(step.get("hits") or "—")
        rows.append(
            "<tr>"
            f"<td>{html_escape(step.get('index', ''))}</td>"
            f"<td><code>{html_escape(step.get('cmd', ''))}</code></td>"
            f"<td><span class='pill {step.get('tone')}'>{html_escape(step.get('label'))}</span></td>"
            f"<td class='wrap' title='{html_escape(step.get('reason') or '')}'>{html_escape(step.get('reason') or '—')}</td>"
            f"<td><code>{html_escape(step.get('route') or '—')}</code></td>"
            f"<td>{html_escape(step.get('left') or '—')}</td>"
            f"<td>{html_escape(step.get('right') or '—')}</td>"
            f"<td>{leftover}</td>"
            f"<td>{html_escape(display_hit_layer(str(step.get('hitLayer') or '')))}</td>"
            f"<td>{html_escape(step.get('hitCount'))}</td>"
            f"<td class='wrap' title='{html_escape(hits)}'>{html_escape(clip(hits, 42))}</td>"
            f"<td>{html_escape(wall_text)}</td>"
            f"<td>{html_escape(jank_text)}</td>"
            f"<td>{html_escape(display_glass(str(step.get('glass') or '')))}</td>"
            f"<td class='wrap' title='{html_escape(step.get('queue') or '')}'>{html_escape(clip(str(step.get('queue') or '—'), 36))}</td>"
            f"<td>{html_escape(step.get('env') or '—')}</td>"
            f"<td>{html_escape(step.get('finishedAt') or step.get('startedAt') or '—')}</td>"
            "</tr>"
        )
    return (
        '<div class="sheet-scroll"><table class="sheet">'
        "<thead><tr>"
        "<th>#</th><th>命令</th><th>结果</th><th>原因</th><th>停在哪一页</th>"
        "<th>左栏</th><th>右栏</th><th>还留着旧页</th><th>横屏栏还是底栏</th><th>能点几处</th>"
        "<th>屏幕上能点到什么</th><th>耗时</th><th>掉帧</th><th>毛玻璃还在不在</th><th>推理排队</th><th>前台还是后台</th><th>时间</th>"
        "</tr></thead>"
        f"<tbody>{''.join(rows)}</tbody></table></div>"
    )


def render_intent_block(cluster: dict) -> str:
    steps = cluster["steps"]
    labels = [str(s.get("index", "")) for s in steps]
    janks = [as_number(s.get("jank")) for s in steps]
    walls = [as_number(s.get("wallMs")) for s in steps]
    show_chart = cluster["family"] == "scroll" or any((j or 0) > 0 for j in janks)
    if cluster["family"] in {"navigate", "article", "inference", "home"} and len(steps) >= 2:
        show_chart = True
    chart = svg_metric_chart(labels, janks, walls) if show_chart else ""
    chart_card = ""
    if chart:
        chart_card = (
            '<div class="card">'
            '<div class="legend"><span><i class="jank"></i>掉帧</span>'
            '<span><i class="wall"></i>耗时</span></div>'
            f"{chart}</div>"
        )
    pane = ""
    if cluster["family"] in {"navigate", "article"}:
        pane = f'<div class="card">{pane_track(steps)}</div>'
    shots = []
    for step in steps:
        cap = f"{step.get('index', '')}. {step.get('cmd', '')}"
        shots.append(phone_figure(step.get("uri") or "", cap))
    gallery = f'<div class="card"><div class="gallery">{"".join(shots)}</div></div>' if shots else ""
    infer_lines: list[str] = []
    seen = set()
    for step in steps:
        for line in step.get("inference") or []:
            if line in seen:
                continue
            seen.add(line)
            infer_lines.append(line)
    infer_html = ""
    if infer_lines:
        items = "".join(f"<li>{html_escape(line)}</li>" for line in infer_lines[-16:])
        infer_html = (
            '<div class="card"><div class="legend">手机上跑模型</div>'
            f'<ol class="infer">{items}</ol></div>'
        )
    counts = f"{len(steps)} 步"
    return (
        f'<section class="intent" id="{html_escape(cluster["id"])}">'
        f'<h2>{html_escape(cluster["index"])}. {html_escape(cluster["title"])}</h2>'
        f'<p class="lead">{html_escape(cluster["hint"])} · {html_escape(counts)}</p>'
        f"{chart_card}{pane}"
        f'<div class="card">{intent_table(steps)}</div>'
        f"{gallery}{infer_html}"
        "</section>"
    )


def render_html(session: Path) -> str:
    meta = read_json(session / "session.json", {})
    commands = [enrich_step(session, item) for item in list(meta.get("commands") or [])]
    clusters = group_intent_clusters(commands)
    ok = sum(1 for c in commands if c.get("outcome") == "SUCCESS")
    fail = sum(1 for c in commands if c.get("outcome") and c.get("outcome") != "SUCCESS")
    total = len(commands)
    rate = int(round(100 * ok / total)) if total else 0
    ended = meta.get("endedAt") or "进行中"
    logcat = session / "host-logcat.log"
    logcat_size = logcat.stat().st_size if logcat.is_file() else 0
    nav = []
    blocks = []
    for cluster in clusters:
        worst = "ok"
        for step in cluster["steps"]:
            if step.get("tone") == "bad":
                worst = "bad"
                break
            if step.get("tone") == "warn" and worst != "bad":
                worst = "warn"
        nav.append(
            f'<a href="#{html_escape(cluster["id"])}">{html_escape(cluster["title"])}'
            f'<span class="hint">{len(cluster["steps"])} 步 · '
            f'<span class="pill {worst}">{html_escape("失败" if worst == "bad" else ("异常" if worst == "warn" else "通过"))}</span>'
            f"</span></a>"
        )
        blocks.append(render_intent_block(cluster))
    return build_session_html(
        title=html_escape(meta.get("id") or session.name),
        package=html_escape(meta.get("package", "")),
        started=html_escape(meta.get("startedAt") or "—"),
        ended=html_escape(ended),
        session_path=html_escape(str(session)),
        logcat_size=logcat_size,
        total=total,
        ok=ok,
        fail=fail,
        rate=rate,
        nav_items="".join(nav),
        overview_id="overview",
        intent_blocks="".join(blocks),
    )


def write_html(session: Path) -> Path:
    html = render_html(session)
    assert_html_copy(html)
    dest = session / "summary.html"
    dest.write_text(html, encoding="utf-8")
    ROOT.mkdir(parents=True, exist_ok=True)
    LATEST_HTML.write_text(html, encoding="utf-8")
    LATEST_HTML_ZH.write_text(html, encoding="utf-8")
    return dest


def observe_bits(resp: dict) -> tuple[str, str]:
    observe = resp.get("observe") or {}
    ui = observe.get("ui") or {}
    route = ui.get("route") or ""
    hits = ui.get("hits")
    if isinstance(hits, list):
        hit_text = ",".join(str(h) for h in hits[:12])
    else:
        hit_text = str(ui.get("summary") or "")
    return str(route), hit_text


def cmd_begin(args: argparse.Namespace) -> None:
    session = ensure_session()
    start_logcat(session)
    cmd_dir = next_command_dir(session, args.cmd)
    write_json(
        cmd_dir / "request.json",
        {
            "cmd": args.cmd,
            "startedAt": datetime.now().isoformat(timespec="seconds"),
            "package": args.package,
        },
    )
    meta = read_json(session / "session.json", {})
    meta["lastCommandAt"] = datetime.now().isoformat(timespec="seconds")
    write_json(session / "session.json", meta)
    out = {"session": str(session), "commandDir": str(cmd_dir)}
    if args.out:
        Path(args.out).write_text(json.dumps(out, ensure_ascii=False), encoding="utf-8")
    else:
        print(json.dumps(out, ensure_ascii=False))


def cmd_finish(args: argparse.Namespace) -> None:
    session = Path(args.session)
    cmd_dir = Path(args.command_dir)
    resp: dict = {}
    if args.response_file:
        resp = read_json(Path(args.response_file), {})
    elif args.response:
        try:
            resp = json.loads(args.response)
        except Exception:
            resp = {"raw": args.response}
    write_json(cmd_dir / "response.json", resp)
    observe = resp.get("observe")
    if observe is not None:
        write_json(cmd_dir / "observe.json", observe)
    request = read_json(cmd_dir / "request.json", {})
    cmd_name = str(request.get("cmd") or "")
    if cmd_name not in GUIDE_CMDS:
        capture_screenshot(cmd_dir)
    if cmd_name not in GUIDE_CMDS and cmd_name != "ping":
        pull_device_logs(session, args.package, cmd_dir / "device-debug-session-logs")
    observe = resp.get("observe") if isinstance(resp.get("observe"), dict) else {}
    timeline = str(((observe.get("queue") or {}).get("timeline")) or "")
    inference = (
        extract_inference(session, cmd_dir, timeline)
        if command_owns_inference(cmd_name)
        else []
    )
    write_json(cmd_dir / "inference.json", inference)
    if observe:
        observe = dict(observe)
        if inference:
            observe["inference"] = inference
        else:
            observe.pop("inference", None)
        write_json(cmd_dir / "observe.json", observe)
        resp = dict(resp)
        resp["observe"] = observe
        write_json(cmd_dir / "response.json", resp)
    outcome, reason = outcome_of(resp)
    route, hits = observe_bits(resp)
    meta = read_json(session / "session.json", {})
    commands = list(meta.get("commands") or [])
    commands.append(
        {
            "index": len(commands) + 1,
            "cmd": request.get("cmd") or cmd_dir.name,
            "dir": str(cmd_dir),
            "outcome": outcome,
            "reason": reason,
            "route": route,
            "hits": hits,
            "startedAt": request.get("startedAt"),
            "finishedAt": datetime.now().isoformat(timespec="seconds"),
        }
    )
    meta["commands"] = commands
    meta["package"] = args.package
    write_json(session / "session.json", meta)
    if os.environ.get("LSCTL_DEFER_HTML") != "1":
        write_html(session)
    print(
        json.dumps({"session": str(session), "html": str(LATEST_HTML)}, ensure_ascii=False),
        file=sys.stderr,
    )


def cmd_end(_: argparse.Namespace) -> None:
    session = session_dir_from_current() or (Path(CURRENT.read_text().strip()) if CURRENT.is_file() else None)
    if session is None or not Path(session).is_dir():
        print(json.dumps({"ok": False, "reason": "没有进行中的会话"}, ensure_ascii=False))
        return
    session = Path(session)
    stop_logcat(session)
    meta = read_json(session / "session.json", {})
    meta["endedAt"] = datetime.now().isoformat(timespec="seconds")
    write_json(session / "session.json", meta)
    html = write_html(session)
    print(json.dumps({"ok": True, "session": str(session), "html": str(html), "latest": str(LATEST_HTML)}, ensure_ascii=False))


def cmd_render(args: argparse.Namespace) -> None:
    if args.session:
        session = Path(args.session)
    else:
        raw = CURRENT.read_text(encoding="utf-8").strip() if CURRENT.is_file() else ""
        session = Path(raw) if raw else None
    if session is None or not session.is_dir():
        print(json.dumps({"ok": False, "reason": "找不到会话目录"}, ensure_ascii=False))
        return
    html = write_html(session)
    print(json.dumps({"ok": True, "session": str(session), "html": str(html), "latest": str(LATEST_HTML)}, ensure_ascii=False))


def cmd_start(_: argparse.Namespace) -> None:
    if CURRENT.is_file():
        old = session_dir_from_current()
        if old is not None:
            stop_logcat(old)
            meta = read_json(old / "session.json", {})
            meta["endedAt"] = datetime.now().isoformat(timespec="seconds")
            write_json(old / "session.json", meta)
            write_html(old)
    session = create_session()
    start_logcat(session)
    print(json.dumps({"ok": True, "session": str(session)}, ensure_ascii=False))


def main() -> None:
    parser = argparse.ArgumentParser(description="lsctl Mac 会话落盘")
    sub = parser.add_subparsers(dest="action", required=True)
    b = sub.add_parser("begin")
    b.add_argument("--cmd", required=True)
    b.add_argument("--package", default=PACKAGE_DEFAULT)
    b.add_argument("--out")
    b.set_defaults(func=cmd_begin)
    f = sub.add_parser("finish")
    f.add_argument("--session", required=True)
    f.add_argument("--command-dir", required=True)
    f.add_argument("--package", default=PACKAGE_DEFAULT)
    f.add_argument("--response-file")
    f.add_argument("--response")
    f.set_defaults(func=cmd_finish)
    e = sub.add_parser("end")
    e.set_defaults(func=cmd_end)
    s = sub.add_parser("start")
    s.set_defaults(func=cmd_start)
    r = sub.add_parser("render")
    r.add_argument("--session")
    r.set_defaults(func=cmd_render)
    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
