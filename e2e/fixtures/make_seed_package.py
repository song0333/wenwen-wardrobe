#!/usr/bin/env python3
"""生成 E2E 种子 Muse 标签包（合成数据，非真人衣物）。

8 件：6 件 ready（上装/下装/连衣裙/鞋/外套/包，够今日洗牌凑套与
搭配五槽）加 2 件批量确认跳过件（Issue #593/#565：1 件品类置信
0.5 落缺必填、1 件季节置信 0.8 落待核对），flow01 断言跳过明示后
衣橱仍为 6 件，下游流程依赖不变。
用法：python3 make_seed_package.py <输出路径.wenwen-muse>
包格式与 MuseImportDataTest.buildPackage 一致（manifest/labels/
checksums/signature + photos），照片为纯色 JPEG 加注释段区分哈希。
"""
import base64
import hashlib
import json
import sys
import zipfile

TEMPLATE_JPEG = base64.b64decode(
    "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAYEBQYFBAYGBQYHBwYIChAKCgkJChQODwwQFxQYGBcUFhYaHSUfGhsjHBYWICwgIyYnKSopGR8tMC0oMCUoKSj/2wBDAQcHBwoIChMKChMoGhYaKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCj/wAARCACgAHgDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD1+iiisT6EKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKAP/Z"
)

ITEMS = [
    ("seed-top", "粉色针织开衫", "TOP", "CARDIGAN", "PINK"),
    ("seed-bottom", "蓝色直筒牛仔裤", "BOTTOM", "JEANS", "BLUE"),
    ("seed-dress", "红色连衣裙", "DRESS", "DRESS", "RED"),
    ("seed-shoes", "白色运动鞋", "SHOES", "SNEAKERS", "NEUTRAL"),
    ("seed-coat", "米色大衣", "OUTERWEAR", "COAT", "BEIGE_BROWN"),
    ("seed-bag", "绿色托特包", "BAG", "TOTE", "GREEN"),
    # 跳过件（#565）：品类置信低于 0.7 时品类被清为缺必填；
    # 季节置信 0.7-0.9 时值保留但标待核对，批量确认跳过留队列。
    ("seed-skip-missing", "灰色卫衣", "TOP", "HOODIE", "NEUTRAL"),
    ("seed-skip-unverified", "黑色长裤", "BOTTOM", "TROUSERS", "NEUTRAL"),
]

CONFIDENCE_OVERRIDES = {
    "seed-skip-missing": {"category": 0.5},
    "seed-skip-unverified": {"seasons": 0.8},
}


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def photo(seed: str) -> bytes:
    # JPEG 注释段（FF FE + 长度）插在 SOI 后，解码忽略、哈希区分
    comment = seed.encode()
    segment = b"\xff\xfe" + (len(comment) + 2).to_bytes(2, "big") + comment
    return TEMPLATE_JPEG[:2] + segment + TEMPLATE_JPEG[2:]


def main() -> None:
    out = sys.argv[1] if len(sys.argv) > 1 else "seed.wenwen-muse"
    items = []
    files = {}
    for item_id, name, category, sub, color in ITEMS:
        items.append({
            "id": item_id,
            "photo": f"photos/{item_id}.jpg",
            "name": name,
            "category": category,
            "seasons": ["SPRING", "AUTUMN"],
            "params": {"subcategory": sub, "colorFamily": color, "warmth": 3},
            "confidence": {**{"name": 0.95, "category": 0.98, "seasons": 0.95,
                              "subcategory": 0.92, "warmth": 0.95},
                           **CONFIDENCE_OVERRIDES.get(item_id, {})},
        })
        files[f"photos/{item_id}.jpg"] = photo(item_id)
    manifest = {
        "format": "wenwen-muse-import", "formatVersion": 1,
        "packageId": "562e0000-0000-4000-8000-000000000562", "createdAt": "2026-12-25T00:00:00+08:00",
        "producer": {"name": "muse", "version": "e2e-seed"},
        "itemCount": len(items), "tagSchemaVersion": 1,
    }
    files["manifest.json"] = json.dumps(manifest).encode()
    files["labels.json"] = json.dumps({"items": items}).encode()
    checksums = {"algorithm": "sha256",
                 "files": {n: sha256(d) for n, d in files.items()}}
    checksums_bytes = json.dumps(checksums).encode()
    signature = {"algorithm": "sha256-integrity", "source": "muse",
                 "packageId": "562e0000-0000-4000-8000-000000000562",
                 "checksumsSha256": sha256(checksums_bytes),
                 "createdAt": "2026-12-25T00:00:00+08:00"}
    files["checksums.json"] = checksums_bytes
    files["signature.json"] = json.dumps(signature).encode()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in files.items():
            z.writestr(name, data)
    print(out)


if __name__ == "__main__":
    main()
