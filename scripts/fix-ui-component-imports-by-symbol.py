#!/usr/bin/env python3
"""Rewrite ui.components imports to ui.unified / ui.business by top-level symbol."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main/java/com/xmankevin/lightspot/ui"
COMPONENTS_PKG = "com.xmankevin.lightspot.ui.components"

# Symbols that remain in UnifiedPanel.kt / components package
COMPONENTS_SYMBOLS = {
    "GlobalPanelController",
    "GlobalPanelHost",
    "GlobalPanelType",
    "LocalGlobalPanelController",
    "UnifiedPanel",
    "UnifiedPanelWithDialogHost",
    "UnifiedPanelHeaderBar",
    "TagSelectionPanelContent",
    "InfoSelectionPanelContent",
    "AiInsightScopePanelContent",
    "HiddenTagsPanelContent",
    "FollowTagSelectChipGrid",
    "PagedFlowTagLayout",
    "rememberUnifiedPanelDisplayFraction",
    "rememberUnifiedPanelScrollableMaxHeight",
    "buildAiInsightScopeTitle",
    "UnifiedTagWithVisibilityAnimation",
    "TagSelectionPanelMaxHeightFraction",
    "UnifiedPanelContentTopPadding",
    "UnifiedPanelHeaderBarHeight",
    "UnifiedPanelScrollBelowHeaderSpacing",
    "UnifiedPanelBelowHeaderTightSpacing",
    "UnifiedPanelScopeMissingHintBlockHeight",
    "UnifiedPanelHiddenTagsHintBlockHeight",
    "TagFlowContentSizeAnimMs",
    "LocalCardPanelBackground",
}

DECL = re.compile(
    r"^(?:public |internal |private )?(?:@\w+(?:\([^)]*\))?\s+)*"
    r"(?:data )?(?:sealed )?(?:class|object|fun|val|var|enum class)\s+(\w+)",
    re.MULTILINE,
)


def scan_package(directory: Path, pkg_suffix: str) -> dict[str, str]:
    out: dict[str, str] = {}
    fq = f"com.xmankevin.lightspot.ui.{pkg_suffix}"
    for f in directory.glob("*.kt"):
        text = f.read_text(encoding="utf-8")
        for m in DECL.finditer(text):
            out[m.group(1)] = fq
    return out


def main() -> None:
    symbol_pkg = {}
    symbol_pkg.update(scan_package(APP / "unified", "unified"))
    symbol_pkg.update(scan_package(APP / "business", "business"))

    import_re = re.compile(
        rf"^import {re.escape(COMPONENTS_PKG)}\.(\w+)\s*$",
        re.MULTILINE,
    )

    changed_files = 0
    for kt in (ROOT / "app").rglob("*.kt"):
        text = kt.read_text(encoding="utf-8")
        original = text

        def repl(m: re.Match[str]) -> str:
            sym = m.group(1)
            if sym in COMPONENTS_SYMBOLS:
                return m.group(0)
            pkg = symbol_pkg.get(sym)
            if pkg:
                return f"import {pkg}.{sym}"
            return m.group(0)

        text = import_re.sub(repl, text)
        if text != original:
            kt.write_text(text, encoding="utf-8")
            changed_files += 1

    print(f"Rewrote imports in {changed_files} files; mapped {len(symbol_pkg)} symbols")


if __name__ == "__main__":
    main()
