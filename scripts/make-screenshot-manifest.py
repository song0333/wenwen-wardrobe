#!/usr/bin/env python3
"""为本地截图生成 manifest：截图前后各算一次指纹，输入变了就中止。"""
import hashlib
import json
import struct
import sys
from datetime import datetime, timezone
from pathlib import Path
from importlib import import_module

sys.path.insert(0, str(Path(__file__).resolve().parent))
fingerprint = import_module("screenshot-fingerprint").fingerprint
ROOT = Path(__file__).resolve().parent.parent
LOCAL = ROOT / "local-screenshots"


def png_size(path):
    head = path.read_bytes()[:24]
    return struct.unpack(">II", head[16:24]) if head[:8] == b"\x89PNG\r\n\x1a\n" else None


def main():
    before = fingerprint()
    images = {}
    for mode in ("light", "dark"):
        p = LOCAL / f"after-{mode}.png"
        if not p.exists():
            print(f"缺截图 {p}，先跑 scripts/local-emulator-screenshots.sh 并把图放进 local-screenshots/")
            return 1
        if png_size(p) != (1264, 2800):
            print(f"{p} 尺寸不是 1264x2800（361x800dp 口径）")
            return 1
        images[mode] = {"file": p.name,
                        "sha256": hashlib.sha256(p.read_bytes()).hexdigest()}
    if fingerprint() != before:
        print("截图期间输入已变化，中止生成 manifest，重截")
        return 1
    manifest = {
        "schema": 2,
        "today_input_fingerprint": before,
        "size": [1264, 2800],
        "density_dpi": 560,
        "captured_at": datetime.now(timezone.utc).isoformat(),
        "images": images,
    }
    (LOCAL / "manifest.json").write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")
    print("已生成 local-screenshots/manifest.json")
    return 0


if __name__ == "__main__":
    sys.exit(main())
