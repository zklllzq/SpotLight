#!/usr/bin/env python3
"""Fix imports after ui.components -> ui.unified / ui.business migration."""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main/java/com/xmankevin/lightspot"
COMPONENTS_PKG = "com.xmankevin.lightspot.ui.components"
UNIFIED_PKG = "com.xmankevin.lightspot.ui.unified"
BUSINESS_PKG = "com.xmankevin.lightspot.ui.business"

SKIP_SYMBOLS = frozenset(
    {
        "String",
        "Int",
        "Long",
        "Float",
        "Double",
        "Boolean",
        "Unit",
        "Any",
        "Nothing",
        "List",
        "Set",
        "Map",
        "Array",
        "Pair",
        "Triple",
        "Char",
        "Byte",
        "Short",
        "it",
        "width",
        "height",
        "size",
    }
)

CLASS_DECL = re.compile(
    r"^(?:public |internal |private )?(?:@\w+(?:\([^)]*\))?\s+)*"
    r"(?:data )?(?:sealed )?(?:class|object|enum class)\s+(\w+)",
    re.MULTILINE,
)
VAL_DECL = re.compile(
    r"^(?:public |internal |private )?(?:@\w+(?:\([^)]*\))?\s+)*"
    r"(?:const val|val|var)\s+(\w+)",
    re.MULTILINE,
)
FUN_DECL = re.compile(
    r"^(?:public |internal |private )?(?:@\w+(?:\([^)]*\))?\s+)*"
    r"fun\s+(?:<[^>]+>\s+)?(\w+)\s*\(",
    re.MULTILINE,
)
EXT_FUN = re.compile(
    r"^(?:public |internal |private )?(?:@\w+(?:\([^)]*\))?\s+)*"
    r"fun\s+(?:<[^>]+>\s+)?[\w.]+\.",
    re.MULTILINE,
)

IMPORT_RE = re.compile(
    rf"^import {re.escape(COMPONENTS_PKG)}\.(\w+)\s*$",
    re.MULTILINE,
)
EXISTING_IMPORT_RE = re.compile(r"^import ([\w.]+)\.(\w+)\s*$", re.MULTILINE)


def scan_dir(directory: Path, fq_pkg: str) -> dict[str, str]:
    out: dict[str, str] = {}
    if not directory.exists():
        return out
    for f in directory.glob("*.kt"):
        text = f.read_text(encoding="utf-8")
        for m in CLASS_DECL.finditer(text):
            out.setdefault(m.group(1), fq_pkg)
        for m in VAL_DECL.finditer(text):
            sym = m.group(1)
            if sym not in SKIP_SYMBOLS:
                out.setdefault(sym, fq_pkg)
        for m in FUN_DECL.finditer(text):
            line_start = text.rfind("\n", 0, m.start()) + 1
            line_end = text.find("\n", m.start())
            line = text[line_start : line_end if line_end != -1 else len(text)]
            if EXT_FUN.match(line):
                continue
            sym = m.group(1)
            if sym not in SKIP_SYMBOLS:
                out.setdefault(sym, fq_pkg)
    return out


def components_symbols() -> set[str]:
    panel = APP / "ui/components/UnifiedPanel.kt"
    if not panel.exists():
        return set()
    text = panel.read_text(encoding="utf-8")
    syms: set[str] = set()
    for m in CLASS_DECL.finditer(text):
        syms.add(m.group(1))
    for m in VAL_DECL.finditer(text):
        syms.add(m.group(1))
    for m in FUN_DECL.finditer(text):
        line_start = text.rfind("\n", 0, m.start()) + 1
        line_end = text.find("\n", m.start())
        line = text[line_start : line_end if line_end != -1 else len(text)]
        if EXT_FUN.match(line):
            continue
        syms.add(m.group(1))
    # Private vals in UnifiedPanel.kt — keep only public API
    private_only = {
        "DragHandleWidth",
        "DragHandleHeight",
        "PanelHorizontalGestureSlopDp",
        "UnifiedPanelHeaderBarHeight",
        "UnifiedPanelContentTopPadding",
        "UnifiedPanelScrollBelowHeaderSpacing",
        "UnifiedPanelBelowHeaderTightSpacing",
        "UnifiedPanelScopeMissingHintBlockHeight",
        "UnifiedPanelHiddenTagsHintBlockHeight",
    }
    return syms - private_only


def file_package(text: str) -> str | None:
    m = re.match(r"^package\s+([\w.]+)", text)
    return m.group(1) if m else None


def imported_symbols(text: str) -> set[str]:
    return {m.group(2) for m in EXISTING_IMPORT_RE.finditer(text)}


def add_imports(text: str, imports: list[str]) -> str:
    if not imports:
        return text
    lines = text.splitlines(keepends=True)
    insert_at = 0
    for i, line in enumerate(lines):
        if line.startswith("package "):
            insert_at = i + 1
            break
    # Skip blank lines after package
    while insert_at < len(lines) and lines[insert_at].strip() == "":
        insert_at += 1
    block = "".join(f"{imp}\n" for imp in sorted(set(imports)))
    lines.insert(insert_at, block)
    return "".join(lines)


def main() -> None:
    symbol_pkg: dict[str, str] = {}
    symbol_pkg.update(scan_dir(APP / "ui/unified", UNIFIED_PKG))
    symbol_pkg.update(scan_dir(APP / "ui/business", BUSINESS_PKG))
    comps = components_symbols()
    for sym in comps:
        symbol_pkg[sym] = COMPONENTS_PKG

    # Blur constants live in unified now
    for sym in ("UnifiedPanelMaxBackgroundBlurRadius", "UnifiedPanelMaxScrimAlpha"):
        symbol_pkg[sym] = UNIFIED_PKG

    changed = 0
    for kt in (ROOT / "app").rglob("*.kt"):
        text = kt.read_text(encoding="utf-8")
        original = text
        pkg = file_package(text)

        def repl(m: re.Match[str]) -> str:
            sym = m.group(1)
            if sym in comps:
                return m.group(0)
            target = symbol_pkg.get(sym)
            if target and target != COMPONENTS_PKG:
                return f"import {target}.{sym}"
            if sym in symbol_pkg and symbol_pkg[sym] != COMPONENTS_PKG:
                return f"import {symbol_pkg[sym]}.{sym}"
            return m.group(0)

        text = IMPORT_RE.sub(repl, text)

        # Add missing cross-package imports for business / unified / components panel
        if pkg in {UNIFIED_PKG, BUSINESS_PKG, COMPONENTS_PKG}:
            already = imported_symbols(text)
            same_pkg_syms = set()
            if pkg == UNIFIED_PKG:
                same_pkg_syms = set(scan_dir(APP / "ui/unified", UNIFIED_PKG))
            elif pkg == BUSINESS_PKG:
                same_pkg_syms = set(scan_dir(APP / "ui/business", BUSINESS_PKG))
            elif pkg == COMPONENTS_PKG:
                same_pkg_syms = comps

            needed: list[str] = []
            for sym, fq in symbol_pkg.items():
                if sym in SKIP_SYMBOLS or sym in same_pkg_syms or sym in already:
                    continue
                if fq == pkg:
                    continue
                # Word boundary usage outside imports
                if re.search(rf"(?<![\w.]){re.escape(sym)}\b", text):
                    imp = f"import {fq}.{sym}"
                    if imp not in text:
                        needed.append(imp)
            text = add_imports(text, needed)

        if text != original:
            kt.write_text(text, encoding="utf-8")
            changed += 1

    print(f"Updated {changed} files; symbol map size {len(symbol_pkg)}")


if __name__ == "__main__":
    main()
