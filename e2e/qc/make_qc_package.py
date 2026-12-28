#!/usr/bin/env python3
"""生成 QC 仿真集 54 件脱敏合成标签包（Issue #665，方案四小号版）。

脱敏口径（硬边界）：只留统计形态，不留真人真衣。件数对齐真实标签包
的 54 件规模；类别分布为合成假设（真实包分布尚未统计，见 e2e/qc/README.md
未验证项），图片为纯色合成图，名称为 QC 编号，无备注/品牌/购买信息，
无真实照片、人物照、令牌、短码。生成完全确定性：同一脚本任何机器
产出字节一致的包，哈希登记在 e2e/qc/qc-manifest.json，审计脚本核对。

构成：54 件 = 48 件可直接入库 + 3 件缺必填（品类置信 0.5）
+ 3 件待核对（季节置信 0.8），与种子包跳过规则同口径（#565）。
用法：python3 make_qc_package.py <输出路径.wenwen-muse>
"""
import hashlib
import importlib.util
import json
import sys
import zipfile
from pathlib import Path

# 复用种子包的纯色合成图模板，不复制第二份 base64
_spec = importlib.util.spec_from_file_location(
    "make_seed_package",
    Path(__file__).resolve().parent.parent / "fixtures" / "make_seed_package.py",
)
_seed = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_seed)

QC_VERSION = "qc-v1"
PACKAGE_ID = "665e0000-0000-4000-8000-000000000665"
CREATED_AT = "2026-12-28T00:00:00+08:00"

# 类别分布（合成假设，合计 54）：上装 16 / 下装 12 / 连衣裙 6 /
# 外套 8 / 鞋 7 / 包 5。子品类只用词表内枚举（ItemTagParams.kt）。
DISTRIBUTION = [
    ("TOP", "上装", ["T_SHIRT", "SHIRT", "KNIT_TOP", "CARDIGAN",
                      "SWEATER", "HOODIE", "BLOUSE", "VEST"], 16),
    ("BOTTOM", "下装", ["JEANS", "TROUSERS", "WIDE_LEG_PANTS",
                         "SHORTS", "SKIRT", "PLEATED_SKIRT"], 12),
    ("DRESS", "连衣裙", ["DRESS", "SLIP_DRESS", "SHIRT_DRESS"], 6),
    ("OUTERWEAR", "外套", ["COAT", "DOWN_JACKET", "JACKET",
                            "BLAZER", "TRENCH", "DENIM_JACKET"], 8),
    ("SHOES", "鞋", ["SNEAKERS", "LOAFERS", "MARY_JANES",
                      "BOOTS", "FLATS", "SANDALS"], 7),
    ("BAG", "包", ["TOTE", "SHOULDER_BAG", "CROSSBODY_BAG",
                    "HANDBAG", "BACKPACK"], 5),
]
COLORS = ["NEUTRAL", "BEIGE_BROWN", "PINK", "RED", "GREEN", "BLUE", "PURPLE", "MULTI"]
SEASONS = [["SPRING", "AUTUMN"], ["SUMMER"], ["WINTER"],
           ["SPRING", "SUMMER", "AUTUMN", "WINTER"]]  # 包格式只收春夏秋冬，不收 ALL_SEASON

# 跳过件位置（0 基全局序号）：3 件缺必填 + 3 件待核对，散布不同类别
MISSING_IDX = {3, 20, 41}
UNVERIFIED_IDX = {9, 30, 50}


def build_items():
    items, files, idx = [], {}, 0
    for category, label, subs, count in DISTRIBUTION:
        for n in range(count):
            item_id = f"qc-{category.lower()}-{n + 1:02d}"
            confidence = {"name": 0.95, "category": 0.98, "seasons": 0.95,
                          "subcategory": 0.92, "warmth": 0.95}
            if idx in MISSING_IDX:
                confidence["category"] = 0.5
            if idx in UNVERIFIED_IDX:
                confidence["seasons"] = 0.8
            items.append({
                "id": item_id,
                "photo": f"photos/{item_id}.jpg",
                "name": f"QC{label}{n + 1:02d}",
                "category": category,
                "seasons": SEASONS[idx % len(SEASONS)],
                "params": {"subcategory": subs[n % len(subs)],
                           "colorFamily": COLORS[idx % len(COLORS)],
                           "warmth": idx % 5 + 1},
                "confidence": confidence,
            })
            files[f"photos/{item_id}.jpg"] = _seed.photo(item_id)
            idx += 1
    assert len(items) == 54, len(items)
    return items, files


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def build_package_bytes() -> bytes:
    import io
    items, files = build_items()
    manifest = {
        "format": "wenwen-muse-import", "formatVersion": 1,
        "packageId": PACKAGE_ID, "createdAt": CREATED_AT,
        "producer": {"name": "muse", "version": f"e2e-qc-{QC_VERSION}"},
        "itemCount": len(items), "tagSchemaVersion": 1,
    }
    files["manifest.json"] = json.dumps(manifest, sort_keys=True).encode()
    files["labels.json"] = json.dumps({"items": items}, sort_keys=True).encode()
    checksums = {"algorithm": "sha256",
                 "files": {n: sha256(d) for n, d in sorted(files.items())}}
    checksums_bytes = json.dumps(checksums, sort_keys=True).encode()
    signature = {"algorithm": "sha256-integrity", "source": "muse",
                 "packageId": PACKAGE_ID,
                 "checksumsSha256": sha256(checksums_bytes),
                 "createdAt": CREATED_AT}
    files["checksums.json"] = checksums_bytes
    files["signature.json"] = json.dumps(signature, sort_keys=True).encode()
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for name in sorted(files):
            # 固定时间戳保证跨机器字节一致、哈希可登记核对
            info = zipfile.ZipInfo(name, date_time=(2026, 12, 28, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, files[name])
    return buf.getvalue()


def main() -> None:
    out = sys.argv[1] if len(sys.argv) > 1 else "qc.wenwen-muse"
    data = build_package_bytes()
    Path(out).write_bytes(data)
    print(f"{out} sha256={sha256(data)} items=54 version={QC_VERSION}")


if __name__ == "__main__":
    main()
