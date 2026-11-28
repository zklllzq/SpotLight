#!/usr/bin/env python3
"""One-shot migration: ui/components -> ui/unified + ui/business (no re-export)."""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UI = ROOT / "app/src/main/java/com/xmankevin/lightspot/ui"
COMPONENTS = UI / "components"
UNIFIED = UI / "unified"
BUSINESS = UI / "business"

KEEP_IN_COMPONENTS = {"UnifiedPanel.kt"}

BUSINESS_FILES = {
    "TrackCrossfadeDurationSettingCard.kt",
    "NotInterestedConfirmDialog.kt",
    "AiUserProfileChangeDialog.kt",
    "UnifiedPodcastCard.kt",
    "SummaryCard.kt",
    "PodcastPlaybackProgressLabels.kt",
    "AnomalyStrip.kt",
    "PodcastAutoContinueStopLogic.kt",
    "UnifiedSummarySection.kt",
    "UnifiedImage.kt",
}


def main() -> None:
    UNIFIED.mkdir(parents=True, exist_ok=True)
    BUSINESS.mkdir(parents=True, exist_ok=True)

    moved: dict[str, str] = {}  # filename -> new package suffix (unified|business)

    for path in sorted(COMPONENTS.glob("*.kt")):
        name = path.name
        if name in KEEP_IN_COMPONENTS:
            continue
        target_dir = BUSINESS if name in BUSINESS_FILES else UNIFIED
        pkg = "business" if target_dir is BUSINESS else "unified"
        dest = target_dir / name
        text = path.read_text(encoding="utf-8")
        text = re.sub(
            r"^package com\.xmankevin\.lightspot\.ui\.components\s*$",
            f"package com.xmankevin.lightspot.ui.{pkg}",
            text,
            count=1,
            flags=re.MULTILINE,
        )
        dest.write_text(text, encoding="utf-8")
        path.unlink()
        moved[name] = pkg

    # Update imports across app sources and tests
    app_root = ROOT / "app"
    kt_files = list(app_root.rglob("*.kt"))
    for kt in kt_files:
        content = kt.read_text(encoding="utf-8")
        original = content
        for name, pkg in moved.items():
            stem = name.removesuffix(".kt")
            old = f"com.xmankevin.lightspot.ui.components.{stem}"
            new = f"com.xmankevin.lightspot.ui.{pkg}.{stem}"
            content = content.replace(old, new)
        if content != original:
            kt.write_text(content, encoding="utf-8")

    print(f"Migrated {len(moved)} files ({sum(1 for p in moved.values() if p=='business')} business, "
          f"{sum(1 for p in moved.values() if p=='unified')} unified)")
    print(f"Kept in components: {KEEP_IN_COMPONENTS}")


if __name__ == "__main__":
    main()
