"""CLI 总结 HTML：按测试意图汇总，侧栏导航，意图内一张横滑表。"""
from __future__ import annotations

REPORT_CSS = """
:root {
  --bg: #f5f5f7;
  --surface: #ffffff;
  --grouped: #ffffff;
  --label: #1d1d1f;
  --secondary: #86868b;
  --tertiary: #6e6e73;
  --sep: rgba(60,60,67,.12);
  --blue: #007aff;
  --green: #34c759;
  --red: #ff3b30;
  --orange: #ff9f0a;
  --fill: #e5e5ea;
  --shadow: 0 8px 28px rgba(0,0,0,.08);
  --radius: 18px;
  --side: 228px;
}
@media (prefers-color-scheme: dark) {
  :root {
    --bg: #000000;
    --surface: #1c1c1e;
    --grouped: #1c1c1e;
    --label: #f5f5f7;
    --secondary: #98989d;
    --tertiary: #8e8e93;
    --sep: rgba(84,84,88,.55);
    --blue: #0a84ff;
    --green: #30d158;
    --red: #ff453a;
    --orange: #ffd60a;
    --fill: #2c2c2e;
    --shadow: 0 10px 32px rgba(0,0,0,.45);
  }
}
* { box-sizing: border-box; }
html, body { margin: 0; padding: 0; }
body {
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", "SF Pro Display",
    "PingFang SC", "Helvetica Neue", sans-serif;
  background: var(--bg);
  color: var(--label);
  -webkit-font-smoothing: antialiased;
}
.shell { display: grid; grid-template-columns: var(--side) minmax(0, 1fr); min-height: 100vh; }
.side-nav {
  position: sticky; top: 0; height: 100vh; overflow: auto;
  padding: 22px 12px 40px; border-right: .5px solid var(--sep);
  background: var(--surface);
}
.side-nav .brand { color: var(--blue); font-size: 12px; font-weight: 700; letter-spacing: .04em; padding: 0 8px 10px; }
.side-nav a {
  display: block; text-decoration: none; color: var(--label);
  padding: 8px 10px; border-radius: 10px; font-size: 13px; line-height: 1.35;
}
.side-nav a:hover { background: var(--fill); }
.side-nav a.active { background: color-mix(in srgb, var(--blue) 16%, transparent); color: var(--blue); }
.side-nav .hint { display: block; font-size: 11px; color: var(--secondary); font-weight: 400; margin-top: 2px; }
.main { min-width: 0; padding: 28px 22px 80px; }
.hero { padding: 4px 4px 18px; }
.eyebrow { color: var(--blue); font-size: 13px; font-weight: 600; letter-spacing: .02em; }
h1 { font-size: 32px; line-height: 1.12; font-weight: 700; letter-spacing: -.03em; margin: 6px 0 8px; }
.sub { color: var(--secondary); font-size: 15px; line-height: 1.45; }
.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(72px, 140px));
  gap: 12px;
  margin: 8px 0 22px;
  max-width: 640px;
}
.stat {
  background: var(--surface); border-radius: var(--radius); padding: 16px 18px;
  box-shadow: var(--shadow);
}
.stat .n { font-size: 28px; font-weight: 700; letter-spacing: -.03em; font-variant-numeric: tabular-nums; }
.stat .l { margin-top: 4px; font-size: 12px; color: var(--secondary); }
.stat.ok .n { color: var(--green); }
.stat.bad .n { color: var(--red); }
.intent { scroll-margin-top: 16px; margin-bottom: 22px; }
.intent > h2 { font-size: 22px; margin: 0 0 4px; letter-spacing: -.02em; }
.intent .lead { color: var(--secondary); font-size: 13px; margin: 0 0 12px; }
.card {
  background: var(--grouped); border-radius: var(--radius);
  box-shadow: var(--shadow); overflow: hidden; margin-bottom: 12px;
}
.legend { display: flex; gap: 14px; padding: 10px 14px 0; font-size: 12px; color: var(--secondary); }
.legend i { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: 4px; }
.legend .jank { background: var(--orange); }
.legend .wall { background: var(--blue); }
.chart-wrap {
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  max-width: 100%;
  padding: 4px 12px 12px;
}
.chart {
  display: block;
  height: 180px;
  max-height: 180px;
  width: min(100%, var(--plot-w, 520px));
}
.chart-lab { font-size: 10px; fill: var(--secondary); }
.sheet-scroll { overflow-x: auto; -webkit-overflow-scrolling: touch; }
table.sheet { min-width: 1280px; width: max-content; border-collapse: collapse; font-size: 13px; }
table.sheet th, table.sheet td {
  padding: 10px 12px; text-align: left; border-bottom: .5px solid var(--sep); vertical-align: top;
  white-space: nowrap;
}
table.sheet td.wrap { white-space: normal; max-width: 280px; word-break: break-all; }
table.sheet th { color: var(--secondary); font-weight: 600; font-size: 12px; position: sticky; top: 0; background: var(--grouped); }
table.sheet tr:last-child td { border-bottom: 0; }
.gallery { display: flex; gap: 14px; overflow-x: auto; padding: 16px 16px 8px;
  scroll-snap-type: x mandatory; -webkit-overflow-scrolling: touch; }
.gallery::-webkit-scrollbar { height: 0; }
.phone { scroll-snap-align: start; width: 196px; margin: 0; flex: 0 0 auto; }
.phone.tall { width: 240px; }
.bezel {
  background: #1d1d1f; border-radius: 16px; padding: 6px;
  box-shadow: inset 0 0 0 1px rgba(255,255,255,.08), 0 10px 24px rgba(0,0,0,.18);
}
.shot-open {
  display: block; width: 100%; margin: 0; padding: 0; border: 0;
  background: #000; border-radius: 11px; overflow: hidden; cursor: zoom-in;
}
.shot-open img {
  display: block; width: 100%; height: auto; object-fit: contain;
  object-position: center; vertical-align: middle;
}
.bezel .ph {
  min-height: 120px; display: flex; align-items: center; justify-content: center;
  color: #a1a1a6; font-size: 12px; text-align: center; padding: 16px;
  background: linear-gradient(180deg, #2c2c2e, #1d1d1f); border-radius: 11px;
}
figcaption { margin: 8px 2px 0; font-size: 12px; color: var(--secondary); text-align: center; }
.pane-scroll { overflow-x: auto; -webkit-overflow-scrolling: touch; padding: 12px 14px 16px; }
.pane-track { display: flex; gap: 8px; }
.pane-col {
  flex: 0 0 108px; border-radius: 12px; background: color-mix(in srgb, var(--fill) 70%, transparent);
  padding: 8px 10px; font-size: 12px;
}
.pane-i { color: var(--secondary); font-weight: 600; margin-bottom: 6px; }
.pane-l, .pane-r, .pane-lo { margin-top: 4px; word-break: break-all; }
.infer { margin: 0; padding: 12px 18px 16px 32px; font-size: 12px; line-height: 1.45; color: var(--secondary); }
.infer li { margin: 0 0 6px; word-break: break-all; }
.lb {
  position: fixed; inset: 0; z-index: 80;
  display: flex; align-items: center; justify-content: center;
  padding: 28px 20px 36px; background: rgba(0,0,0,.78);
  -webkit-backdrop-filter: blur(18px); backdrop-filter: blur(18px);
}
.lb[hidden] { display: none; }
.lb-frame { max-width: min(96vw, 1280px); max-height: 92vh; text-align: center; }
.lb-frame img {
  display: block; max-width: 96vw; max-height: 84vh;
  width: auto; height: auto; object-fit: contain;
  border-radius: 12px; box-shadow: 0 16px 48px rgba(0,0,0,.4);
  background: #000;
}
.lb-cap { margin: 12px 8px 0; color: #f5f5f7; font-size: 13px; }
.lb-close {
  position: absolute; top: 16px; right: 16px;
  width: 36px; height: 36px; border: 0; border-radius: 999px;
  background: rgba(255,255,255,.16); color: #fff; font-size: 22px; line-height: 36px;
  cursor: pointer;
}
.lb-close:hover { background: rgba(255,255,255,.28); }
code { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; }
.pill {
  display: inline-flex; align-items: center; gap: 4px;
  padding: 2px 8px; border-radius: 999px; font-size: 12px; font-weight: 600;
}
.pill.ok { background: rgba(52,199,89,.16); color: var(--green); }
.pill.bad { background: rgba(255,59,48,.16); color: var(--red); }
.pill.warn { background: rgba(255,159,10,.18); color: var(--orange); }
.pill.muted { background: var(--fill); color: var(--secondary); }
.bar { height: 8px; border-radius: 99px; background: var(--fill); overflow: hidden; margin: 10px 0 0; }
.bar > i { display: block; height: 100%; background: var(--green); border-radius: 99px; }
.foot { color: var(--tertiary); font-size: 12px; line-height: 1.5; padding: 8px 4px 0; }
@media (max-width: 860px) {
  .shell { grid-template-columns: 1fr; }
  .side-nav {
    position: sticky; top: 0; z-index: 20; height: auto;
    display: flex; gap: 6px; overflow-x: auto; border-right: 0;
    border-bottom: .5px solid var(--sep); padding: 10px 12px;
  }
  .side-nav .brand { display: none; }
  .side-nav a { flex: 0 0 auto; white-space: nowrap; }
  .side-nav .hint { display: none; }
  .stats { grid-template-columns: 1fr 1fr; }
  .phone { width: 168px; }
  .phone.tall { width: 168px; }
}
"""

REPORT_JS = """
(function () {
  var box = document.getElementById("lb");
  var img = document.getElementById("lb-img");
  var cap = document.getElementById("lb-cap");
  if (box && img) {
    function closeLb() {
      box.hidden = true;
      img.removeAttribute("src");
      document.body.style.overflow = "";
    }
    function openLb(src, title) {
      if (!src) return;
      img.src = src;
      img.alt = title || "";
      if (cap) cap.textContent = title || "";
      box.hidden = false;
      document.body.style.overflow = "hidden";
    }
    document.addEventListener("click", function (e) {
      var open = e.target.closest(".shot-open");
      if (open) {
        var shot = open.querySelector("img");
        if (shot && shot.src) {
          e.preventDefault();
          openLb(shot.src, open.getAttribute("data-caption") || open.getAttribute("aria-label") || "");
        }
        return;
      }
      if (e.target === box || e.target.closest("[data-lb-close]")) closeLb();
    });
    document.addEventListener("keydown", function (e) {
      if (e.key === "Escape" && !box.hidden) closeLb();
    });
  }
  var links = Array.prototype.slice.call(document.querySelectorAll(".side-nav a[href^='#']"));
  var sections = links.map(function (a) {
    return { a: a, el: document.getElementById((a.getAttribute("href") || "").slice(1)) };
  }).filter(function (s) { return s.el; });
  function syncNav() {
    var current = sections[0];
    sections.forEach(function (s) {
      if (s.el.getBoundingClientRect().top <= 88) current = s;
    });
    links.forEach(function (a) { a.classList.remove("active"); });
    if (current) current.a.classList.add("active");
  }
  document.addEventListener("scroll", syncNav, { passive: true });
  syncNav();
})();
"""


def clip(text: str, limit: int = 48) -> str:
    raw = str(text or "")
    return raw if len(raw) <= limit else raw[: limit - 1] + "…"


def build_session_html(
    *,
    title: str,
    package: str,
    started: str,
    ended: str,
    session_path: str,
    logcat_size: int,
    total: int,
    ok: int,
    fail: int,
    rate: int,
    nav_items: str,
    overview_id: str,
    intent_blocks: str,
) -> str:
    fail_cls = " bad" if fail else ""
    return f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8"/>
  <meta name="viewport" content="width=device-width, initial-scale=1"/>
  <title>光点 CLI · {title}</title>
  <style>{REPORT_CSS}</style>
</head>
<body>
  <div class="shell">
    <nav class="side-nav" aria-label="测试意图">
      <div class="brand">CLI 报告</div>
      <a href="#{overview_id}" class="active">概览<span class="hint">{total} 步 · {rate}%</span></a>
      {nav_items}
    </nav>
    <div class="main">
      <header class="hero" id="{overview_id}">
        <div class="eyebrow">LightSpot</div>
        <h1>CLI 测试报告</h1>
        <p class="sub">{title} · {package}<br/>{started} → {ended}</p>
        <div class="bar" aria-hidden="true"><i style="width:{rate}%"></i></div>
      </header>
      <section class="stats">
        <div class="stat"><div class="n">{total}</div><div class="l">命令</div></div>
        <div class="stat ok"><div class="n">{ok}</div><div class="l">成功</div></div>
        <div class="stat{fail_cls}"><div class="n">{fail}</div><div class="l">失败</div></div>
        <div class="stat"><div class="n">{rate}%</div><div class="l">通过率</div></div>
      </section>
      {intent_blocks if intent_blocks else '<section class="card"><p class="foot" style="padding:16px">还没有命令。</p></section>'}
      <p class="foot">
        左侧按这段在测什么跳转。每一段一张表，可横滑。滑动段有掉帧和耗时图。手机跑模型（端侧推理）只出现在排队写了「端侧」的段落。<br/>
        截图嵌在本页，缩略完整、点击放大，不依赖外链。<br/>
        采集目录 {session_path} · host-logcat {logcat_size} 字节
        （adb logcat -v threadtime -b all）
      </p>
    </div>
  </div>
  <div id="lb" class="lb" hidden>
    <button type="button" class="lb-close" data-lb-close="1" aria-label="关闭">×</button>
    <div class="lb-frame">
      <img id="lb-img" alt=""/>
      <div id="lb-cap" class="lb-cap"></div>
    </div>
  </div>
  <script>{REPORT_JS}</script>
</body>
</html>
"""
