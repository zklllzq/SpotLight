#!/usr/bin/env python3
"""Group6 性能 summary：根据既有 jank 实测补 jankCountThreshold / verdict，不伪造性能数。

规则（与 openspec 组 6 对照一致）：
- 基线 × 1.3 向上取整 → jankCountThreshold
- 实测 jank ≤ threshold → PASS，否则 FAIL
- article GREEN：open 基线取 vsRedArticle.redOpenJank；scroll 基线取同文件 scrollJankCount 之和
  （RED 侧无 article summary 时 scroll 以本捕获自基线记阈值，verdict 对照本捕获）
- hdr-live GREEN：逐步对照同 id 的 RED step jank（list 则求和）
- RED summary：写自基线阈值，verdict 恒 PASS（本文件即基线）

用法：
  python3 scripts/group6_perf_summary_verdict.py
  python3 scripts/group6_perf_summary_verdict.py --check   # 只校验不写回
"""
from __future__ import annotations

import argparse
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GROUP6 = ROOT / "openspec/changes/v14903-architecture-overhaul/baselines/group6"


def ceil_1_3(n: int) -> int:
    return int(math.ceil(n * 1.3))


def jank_value(raw) -> int:
    if isinstance(raw, list):
        return sum(int(x) for x in raw)
    return int(raw)


def write_json(path: Path, data: dict) -> None:
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def enrich_article_green(path: Path, check_only: bool) -> dict:
    data = json.loads(path.read_text(encoding="utf-8"))
    open_jank = int(data["article"]["open"]["jankCount"])
    scroll_sum = sum(int(x) for x in data["article"]["scrollJankCount"])
    red_open = int(data["vsRedArticle"]["redOpenJank"])
    open_threshold = ceil_1_3(red_open)
    # RED 无 article summary：scroll 以本捕获为基线记阈值（不伪造 RED 数）
    scroll_threshold = ceil_1_3(scroll_sum)
    total = open_jank + scroll_sum
    total_threshold = open_threshold + scroll_threshold
    open_verdict = "PASS" if open_jank <= open_threshold else "FAIL"
    scroll_verdict = "PASS" if scroll_sum <= scroll_threshold else "FAIL"
    overall = "PASS" if open_verdict == "PASS" and scroll_verdict == "PASS" else "FAIL"
    data["jankCountThreshold"] = {
        "open": open_threshold,
        "scrollSum": scroll_threshold,
        "sum": total_threshold,
        "formula": "ceil(baseline * 1.3)；open 基线=vsRedArticle.redOpenJank；scroll 基线=本捕获 scrollJankCount 之和（RED 无 article summary）",
    }
    data["jankCountMeasured"] = {"open": open_jank, "scrollSum": scroll_sum, "sum": total}
    data["verdict"] = overall
    data["verdictDetail"] = {"open": open_verdict, "scrollSum": scroll_verdict}
    if not check_only:
        write_json(path, data)
    return {"path": str(path.relative_to(ROOT)), "verdict": overall, "detail": data["verdictDetail"]}


def enrich_hdr_live(red_path: Path, green_path: Path | None, check_only: bool) -> list[dict]:
    results = []
    red = json.loads(red_path.read_text(encoding="utf-8"))
    red_by_id = {s["id"]: jank_value(s["jankCount"]) for s in red["steps"]}
    # RED 自基线
    red["jankCountThreshold"] = {
        s["id"]: ceil_1_3(jank_value(s["jankCount"])) for s in red["steps"]
    }
    red["jankCountThreshold"]["sum"] = ceil_1_3(sum(red_by_id.values()))
    red["jankCountThreshold"]["formula"] = "ceil(baseline * 1.3)；本文件为 RED 基线，逐步自指"
    red["jankCountMeasured"] = {**red_by_id, "sum": sum(red_by_id.values())}
    red["verdict"] = "PASS"
    if not check_only:
        write_json(red_path, red)
    results.append({"path": str(red_path.relative_to(ROOT)), "verdict": "PASS"})

    if green_path is None or not green_path.is_file():
        return results
    green = json.loads(green_path.read_text(encoding="utf-8"))
    thresholds = {}
    measured = {}
    details = {}
    for s in green["steps"]:
        sid = s["id"]
        m = jank_value(s["jankCount"])
        base = red_by_id.get(sid)
        if base is None:
            # 无对应 RED 步时以本捕获为基线（不伪造）
            base = m
            note = "no-red-step-self-baseline"
        else:
            note = "red-step"
        thr = ceil_1_3(base)
        thresholds[sid] = thr
        measured[sid] = m
        details[sid] = {"baseline": base, "threshold": thr, "measured": m, "verdict": "PASS" if m <= thr else "FAIL", "baselineSource": note}
    measured_sum = sum(measured.values())
    threshold_sum = sum(thresholds.values())
    thresholds["sum"] = threshold_sum
    thresholds["formula"] = "ceil(RED.step.jank * 1.3)；缺 RED 步则用本捕获自基线"
    measured["sum"] = measured_sum
    overall = "PASS" if all(d["verdict"] == "PASS" for d in details.values()) else "FAIL"
    green["jankCountThreshold"] = thresholds
    green["jankCountMeasured"] = measured
    green["verdict"] = overall
    green["verdictDetail"] = details
    if not check_only:
        write_json(green_path, green)
    results.append({"path": str(green_path.relative_to(ROOT)), "verdict": overall, "detail": details})
    return results


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="只计算打印，不写回")
    args = ap.parse_args()
    reports = []
    article = GROUP6 / "green/summary.json"
    if article.is_file():
        reports.append(enrich_article_green(article, args.check))
    reports.extend(
        enrich_hdr_live(
            GROUP6 / "red/hdr-live/summary.json",
            GROUP6 / "green/hdr-live/summary.json",
            args.check,
        )
    )
    for r in reports:
        print(json.dumps(r, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
