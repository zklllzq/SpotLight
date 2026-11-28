#!/usr/bin/env python3
"""Fix imports after ui/components -> ui/unified|business migration."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app"


def class_stem(filename: str) -> str:
    return filename.removesuffix(".kt")


def main() -> None:
    unified_dir = ROOT / "app/src/main/java/com/xmankevin/lightspot/ui/unified"
    business_dir = ROOT / "app/src/main/java/com/xmankevin/lightspot/ui/business"

    mapping: dict[str, str] = {}
    for d, pkg in ((unified_dir, "unified"), (business_dir, "business")):
        for f in d.glob("*.kt"):
            stem = class_stem(f.name)
            mapping[stem] = f"com.xmankevin.lightspot.ui.{pkg}.{stem}"

    kt_files = list(APP.rglob("*.kt"))
    count = 0
    for kt in kt_files:
        text = kt.read_text(encoding="utf-8")
        original = text
        for stem, fqcn in mapping.items():
            old = f"com.xmankevin.lightspot.ui.components.{stem}"
            text = text.replace(old, fqcn)
        if text != original:
            kt.write_text(text, encoding="utf-8")
            count += 1

    print(f"Updated imports in {count} files ({len(mapping)} symbols)")


if __name__ == "__main__":
    main()
