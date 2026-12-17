#!/usr/bin/env python3
"""校验截图基准图尺寸：app/src/test/screenshots/*.png 必须全部 361x800。
只读 PNG 头，不依赖第三方库。任一不符退出 1。"""
import glob
import struct
import sys

bad = 0
files = sorted(glob.glob("app/src/test/screenshots/*.png"))
if not files:
    print("没有找到截图基准图")
    sys.exit(1)
for f in files:
    with open(f, "rb") as fh:
        head = fh.read(24)
    w, h = struct.unpack(">II", head[16:24]) if head[:8] == b"\x89PNG\r\n\x1a\n" else (0, 0)
    ok = (w, h) == (361, 800)
    bad += not ok
    print(f"{f} {w}x{h} {'OK' if ok else 'FAIL 须为 361x800'}")
print(f"共 {len(files)} 张，不符 {bad} 张")
sys.exit(1 if bad else 0)
