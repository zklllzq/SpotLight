#!/usr/bin/env python3
"""RSS 正文图媒体探测：对预置 Feed 拉 RSS、抽 img URL，HEAD/Range 嗅探 HEIC/gainmap/Motion。

输出 per-host Markdown + JSON；可选对照 baseline（scripts/rss-media-audit-baseline.json）。
与 app FeedSources.FIXED_SOURCES 对齐，勿单独改一侧。
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from collections import defaultdict
from dataclasses import dataclass, field, asdict
from datetime import datetime, timezone
from html import unescape
from pathlib import Path
from typing import Any
from urllib.parse import urljoin, urlparse

USER_AGENT = (
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
)
ACCEPT_IMAGE = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
RANGE_BYTES = 65536
IMG_ATTR_RE = re.compile(
    r"""(?:src|data-src|data-original|data-lazy-src|data-url)\s*=\s*['"]([^'"]+)['"]""",
    re.IGNORECASE,
)
HEIF_FTYP = (b"heic", b"heix", b"mif1", b"msf1", b"avif", b"avis")
MICROVIDEO_RE = re.compile(rb"microvideooffset[^0-9]{0,8}(\d{3,})", re.IGNORECASE)


def local_tag(tag: str) -> str:
    return tag.split("}", 1)[-1] if "}" in tag else tag


def fetch_bytes(url: str, method: str = "GET", range_header: bool = False) -> tuple[int, dict[str, str], bytes]:
    headers = {
        "User-Agent": USER_AGENT,
        "Accept": ACCEPT_IMAGE,
    }
    if range_header:
        headers["Range"] = f"bytes=0-{RANGE_BYTES - 1}"
    req = urllib.request.Request(url, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            body = resp.read(RANGE_BYTES if range_header else None)
            status = resp.status
            hdrs = {k.lower(): v for k, v in resp.headers.items()}
            return status, hdrs, body
    except urllib.error.HTTPError as e:
        body = e.read(RANGE_BYTES if range_header else None) or b""
        hdrs = {k.lower(): v for k, v in e.headers.items()}
        return e.code, hdrs, body


def looks_like_heif(data: bytes) -> bool:
    if len(data) < 12:
        return False
    if data[4:8] != b"ftyp":
        return False
    brand = data[8:12].lower()
    return brand in HEIF_FTYP


def find_embedded_mp4_offset(data: bytes) -> int | None:
    if looks_like_heif(data):
        return None
    if len(data) < 10:
        return None
    if data[:2] == b"\xff\xd8":
        eoi = data.rfind(b"\xff\xd9")
        start = (eoi + 2) if eoi >= 0 else max(0, len(data) - 2 * 1024 * 1024)
    else:
        start = max(0, len(data) - 2 * 1024 * 1024)
    idx = data.find(b"ftyp", start)
    return idx - 4 if idx >= 4 else None


def sniff_media(data: bytes, content_type: str = "") -> dict[str, bool]:
    lower = data.lower()
    hay = lower[: min(len(lower), 256 * 1024)]
    ct = content_type.lower()
    heic = looks_like_heif(data) or "heic" in ct or "heif" in ct
    gainmap = (
        b"hdrgainmap" in hay
        or b"hdrgainmap" in ct.encode()
        or b"gcontainer:gainmap" in hay
        or b"gainmap" in hay and b"xmp" in hay
    )
    motion = (
        MICROVIDEO_RE.search(data) is not None
        or find_embedded_mp4_offset(data) is not None
        or (heic and b"livephotovideoindex" in hay)
    )
    return {"heic": heic, "gainmap": gainmap, "motion": motion}


def extract_image_urls_from_html(html: str, base: str) -> list[str]:
    if not html:
        return []
    text = unescape(html)
    urls: list[str] = []
    for match in IMG_ATTR_RE.finditer(text):
        raw = match.group(1).strip()
        if not raw or raw.startswith("data:"):
            continue
        abs_url = urljoin(base, raw)
        if abs_url.startswith(("http://", "https://")):
            urls.append(abs_url)
    return urls


def parse_rss_items(xml_bytes: bytes, feed_url: str) -> list[dict[str, str]]:
    root = ET.fromstring(xml_bytes)
    channel = root.find("channel")
    if channel is None:
        channel = root
    items: list[dict[str, str]] = []
    for item in channel.findall(".//item") + channel.findall(".//{*}item"):
        link_el = None
        for child in item:
            if local_tag(child.tag) == "link" and child.text:
                link_el = child.text.strip()
                break
        if not link_el:
            continue
        fields: dict[str, str] = {"link": link_el}
        for child in item:
            tag = local_tag(child.tag)
            if tag in ("description", "content", "encoded", "summary") and child.text:
                fields.setdefault("html", "")
                fields["html"] += child.text
            if tag == "enclosure":
                enc_url = child.attrib.get("url", "")
                if enc_url.startswith("http"):
                    fields.setdefault("enclosures", "")
                    fields["enclosures"] += enc_url + "\n"
        items.append(fields)
    if not items and local_tag(root.tag) == "feed":
        for entry in root.findall("{*}entry") + root.findall("entry"):
            link = ""
            for l in entry.findall("{*}link") + entry.findall("link"):
                href = l.attrib.get("href", "")
                if href:
                    link = href
                    break
            if not link:
                continue
            html_parts: list[str] = []
            for child in entry:
                tag = local_tag(child.tag)
                if tag in ("summary", "content") and (child.text or len(child)):
                    if child.text:
                        html_parts.append(child.text)
                    else:
                        html_parts.append(ET.tostring(child, encoding="unicode", method="text"))
            items.append({"link": link, "html": "".join(html_parts)})
    return items


@dataclass
class ImageProbe:
    url: str
    host: str
    contentType: str = ""
    httpStatus: int = 0
    heic: bool = False
    gainmap: bool = False
    motion: bool = False
    error: str = ""


@dataclass
class FeedReport:
    name: str
    feedUrl: str
    primaryHost: str
    articlesSampled: int = 0
    imageUrlsFound: int = 0
    imagesProbed: int = 0
    heicHits: int = 0
    gainmapHits: int = 0
    motionHits: int = 0
    probes: list[ImageProbe] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)


def host_of(url: str) -> str:
    try:
        return urlparse(url).netloc.lower()
    except Exception:
        return ""


def probe_image(url: str) -> ImageProbe:
    host = host_of(url)
    probe = ImageProbe(url=url, host=host)
    try:
        status, hdrs, body = fetch_bytes(url, method="GET", range_header=True)
        probe.httpStatus = status
        probe.contentType = hdrs.get("content-type", "")
        if not body and status in (405, 501):
            status, hdrs, body = fetch_bytes(url, method="HEAD", range_header=False)
            probe.httpStatus = status
            probe.contentType = hdrs.get("content-type", "")
        sniff = sniff_media(body, probe.contentType)
        probe.heic = sniff["heic"]
        probe.gainmap = sniff["gainmap"]
        probe.motion = sniff["motion"]
    except Exception as exc:  # noqa: BLE001 — maintainer script
        probe.error = str(exc)
    return probe


def audit_feed(
    feed_cfg: dict[str, Any],
    articles_per_feed: int,
    max_images_probe: int,
) -> FeedReport:
    name = feed_cfg["name"]
    feed_url = feed_cfg["url"]
    primary = feed_cfg.get("primaryHost", "")
    report = FeedReport(name=name, feedUrl=feed_url, primaryHost=primary)
    try:
        status, _, xml_body = fetch_bytes(feed_url, method="GET", range_header=False)
        if status >= 400:
            report.errors.append(f"RSS HTTP {status}")
            return report
        items = parse_rss_items(xml_body, feed_url)[:articles_per_feed]
        report.articlesSampled = len(items)
        seen: set[str] = set()
        urls: list[str] = []
        for item in items:
            base = item.get("link", feed_url)
            for u in extract_image_urls_from_html(item.get("html", ""), base):
                if u not in seen:
                    seen.add(u)
                    urls.append(u)
            for line in item.get("enclosures", "").splitlines():
                line = line.strip()
                if line and line not in seen:
                    seen.add(line)
                    urls.append(line)
        report.imageUrlsFound = len(urls)
        for url in urls[:max_images_probe]:
            probe = probe_image(url)
            report.probes.append(probe)
            if probe.heic:
                report.heicHits += 1
            if probe.gainmap:
                report.gainmapHits += 1
            if probe.motion:
                report.motionHits += 1
            time.sleep(0.15)
        report.imagesProbed = len(report.probes)
    except Exception as exc:  # noqa: BLE001
        report.errors.append(str(exc))
    return report


def aggregate_by_host(reports: list[FeedReport]) -> dict[str, dict[str, int]]:
    agg: dict[str, dict[str, int]] = defaultdict(
        lambda: {"probed": 0, "heicHits": 0, "gainmapHits": 0, "motionHits": 0},
    )
    for fr in reports:
        for p in fr.probes:
            h = p.host or "unknown"
            agg[h]["probed"] += 1
            agg[h]["heicHits"] += int(p.heic)
            agg[h]["gainmapHits"] += int(p.gainmap)
            agg[h]["motionHits"] += int(p.motion)
    return dict(agg)


def check_baseline(reports: list[FeedReport], baseline: dict[str, Any]) -> list[str]:
    failures: list[str] = []
    by_name = {r.name: r for r in reports}
    for feed in baseline.get("feeds", []):
        name = feed["name"]
        expected = feed.get("expected", {})
        actual = by_name.get(name)
        if actual is None:
            failures.append(f"缺少 feed 报告: {name}")
            continue
        for key, exp_val in expected.items():
            attr = {
                "heicHits": actual.heicHits,
                "gainmapHits": actual.gainmapHits,
                "motionHits": actual.motionHits,
            }.get(key)
            if attr is None:
                continue
            if attr > exp_val:
                failures.append(
                    f"{name}: {key} 实际={attr} 超过 baseline 期望<={exp_val}",
                )
    return failures


def write_markdown(path: Path, payload: dict[str, Any]) -> None:
    lines = [
        "# RSS Media Audit Report",
        "",
        f"- Generated: {payload['generatedAt']}",
        f"- Baseline survey: {payload.get('baselineSurveyDate', 'n/a')}",
        "",
        "## Per feed",
        "",
        "| Feed | Articles | URLs found | Probed | HEIC | Gainmap | Motion | Errors |",
        "|------|----------|------------|--------|------|---------|--------|--------|",
    ]
    for fr in payload["feeds"]:
        err = "; ".join(fr.get("errors") or []) or "—"
        lines.append(
            f"| {fr['name']} | {fr['articlesSampled']} | {fr['imageUrlsFound']} | "
            f"{fr['imagesProbed']} | {fr['heicHits']} | {fr['gainmapHits']} | "
            f"{fr['motionHits']} | {err} |",
        )
    lines.extend(["", "## Per host", ""])
    lines.append("| Host | Probed | HEIC | Gainmap | Motion |")
    lines.append("|------|--------|------|---------|--------|")
    for host, stats in sorted(payload.get("byHost", {}).items()):
        lines.append(
            f"| {host} | {stats['probed']} | {stats['heicHits']} | "
            f"{stats['gainmapHits']} | {stats['motionHits']} |",
        )
    if payload.get("baselineFailures"):
        lines.extend(["", "## Baseline failures", ""])
        for f in payload["baselineFailures"]:
            lines.append(f"- {f}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description="Audit RSS feed body image URLs for HEIC/HDR/Motion.")
    parser.add_argument(
        "--baseline",
        default="scripts/rss-media-audit-baseline.json",
        help="Baseline JSON (also feed list)",
    )
    parser.add_argument(
        "--output-dir",
        default="build/reports/rss-media-audit",
        help="Report output directory",
    )
    parser.add_argument("--articles-per-feed", type=int, default=3)
    parser.add_argument("--max-images-probe", type=int, default=8)
    parser.add_argument(
        "--check-baseline",
        action="store_true",
        help="Exit 1 if hits exceed baseline expectations",
    )
    args = parser.parse_args()

    baseline_path = Path(args.baseline)
    if not baseline_path.is_file():
        print(f"Baseline not found: {baseline_path}", file=sys.stderr)
        return 2
    baseline = json.loads(baseline_path.read_text(encoding="utf-8"))

    reports: list[FeedReport] = []
    for feed_cfg in baseline.get("feeds", []):
        print(f"[audit] {feed_cfg['name']} …", flush=True)
        reports.append(
            audit_feed(feed_cfg, args.articles_per_feed, args.max_images_probe),
        )

    by_host = aggregate_by_host(reports)
    baseline_failures = check_baseline(reports, baseline) if args.check_baseline else []

    payload: dict[str, Any] = {
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "baselineSurveyDate": baseline.get("surveyDate"),
        "baselineNotes": baseline.get("notes"),
        "feeds": [asdict(r) for r in reports],
        "byHost": by_host,
        "baselineFailures": baseline_failures,
    }

    out_dir = Path(args.output_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    json_path = out_dir / "report.json"
    md_path = out_dir / "report.md"
    json_path.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    write_markdown(md_path, payload)

    print(f"[audit] JSON → {json_path}")
    print(f"[audit] Markdown → {md_path}")

    total_heic = sum(r.heicHits for r in reports)
    total_gain = sum(r.gainmapHits for r in reports)
    total_motion = sum(r.motionHits for r in reports)
    print(
        f"[audit] totals: heic={total_heic} gainmap={total_gain} motion={total_motion} "
        f"baseline_failures={len(baseline_failures)}",
    )

    if baseline_failures:
        for f in baseline_failures:
            print(f"[audit] FAIL: {f}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
