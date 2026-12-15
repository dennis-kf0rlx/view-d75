#!/usr/bin/env python3
"""Generate app/src/main/assets/descriptions.json from docs/manual-descriptions-v2.json.

The asset ships in the APK; the docs file stays the source of truth (it also feeds
the manual). `ref` pointers are dropped: they reference docs/refs/ files that are
deliberately not in the repo (see docs/refs/INDEX.md). Run this whenever the docs
file changes; DescriptionsTest catches a forgotten regen.
"""
import json
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SRC = REPO / "docs" / "manual-descriptions-v2.json"
DST = REPO / "app" / "src" / "main" / "assets" / "descriptions.json"

def main() -> None:
    docs = json.loads(SRC.read_text(encoding="utf-8"))
    asset = {k: {"what": v["what"], "input": v["input"]} for k, v in docs.items()}
    DST.write_text(
        json.dumps(asset, sort_keys=True, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )
    print(f"wrote {DST.relative_to(REPO)}: {len(asset)} entries")

if __name__ == "__main__":
    main()