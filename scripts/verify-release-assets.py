#!/usr/bin/env python3
"""校验源码/更新仓 Release 三件资产是否同一批、互相一致（Issue #285）。

资产名齐全不等于完整：`gh release upload --clobber` 中途失败会留下
新 APK 配旧清单（或反过来），名字都在但 sha256/大小对不上。完整性
口径统一走本脚本：detect 筛完整 Release、release.yml 判断跳过构建、
publish-update-channel.sh 同步渠道前，都用同一套条件，避免三处
口径不一致（终审 P1 clobber 半成品、P2 APK 完整性条件不一致）。

校验内容：
- 清单字段：schemaVersion、packageName、channel、versionName、
  versionCode（按 tag 推导）、apkUrl、apkSize、sha256；
- channel 必须与版本类型一致（-test. 进 test、正式版进 stable），
  给了 --expected-channel 时还必须等于它。自动发版链路传 test，
  清单写 stable 一律拒绝，绝不让自动链路写朋友机渠道（终审 P1）；
- APK 实际 sha256 与大小必须与清单一致（本地文件或 API digest）；
- manifest.json.sig 必须是清单原文的 Ed25519 签名，公钥与 App 内
  UpdateChannelConfig.MANIFEST_PUBLIC_KEY_SPKI_BASE64 同一把。

用法：
  verify-release-assets.py --tag v0.1.0-test.32 --dir DIR
      [--expected-channel test]
  verify-release-assets.py --tag v0.1.0-test.32
      --manifest manifest.json --sig manifest.json.sig
      --apk-digest sha256:<hex> --apk-size 4408105
校验通过打印一行说明并退出 0；不一致打印原因到 stderr 并退出 1。
"""
import argparse
import base64
import hashlib
import json
import re
import subprocess
import sys
import tempfile
from pathlib import Path

# 与 app/src/main/java/com/wenwen/wardrobe/update/UpdateManifest.kt
# 里 UpdateChannelConfig.MANIFEST_PUBLIC_KEY_SPKI_BASE64 同一把公钥；
# 自测会核对两处一致，改钥匙时两处一起改。
MANIFEST_PUBLIC_KEY_SPKI_BASE64 = (
    "MCowBQYDK2VwAyEAGrHNlE2NrN8aFoOODv+CV4stZEXJse6GN+0zwjTDXF8=")

PACKAGE_NAME = "com.wenwen.wardrobe"
STABLE_VERSION = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")
TEST_VERSION = re.compile(r"^(\d+)\.(\d+)\.(\d+)-test\.(\d+)(?:\.(\d))?$")
# 历史例外：test.4.1 实际 versionCode 是 100（见发版手册），
# 不按现行公式推导，避免把已发布旧版误判不完整去覆盖重打。
LEGACY_VERSION_CODES = {"0.1.0-test.4.1": 100}


class AssetMismatch(ValueError):
    """资产不一致：确定性问题，补齐重打可以修复。"""


def version_code(version: str) -> int | None:
    if version in LEGACY_VERSION_CODES:
        return LEGACY_VERSION_CODES[version]
    match = TEST_VERSION.match(version)
    if match:
        major, minor, patch, test_n, sub = match.groups()
        base = int(major) * 10000 + int(minor) * 100 + int(patch)
        return base * 1000 + int(test_n) * 10 + int(sub or 0)
    match = STABLE_VERSION.match(version)
    if match:
        major, minor, patch = match.groups()
        base = int(major) * 10000 + int(minor) * 100 + int(patch)
        return base * 1000 + 999
    return None


def derived_channel(version: str) -> str | None:
    if TEST_VERSION.match(version):
        return "test"
    if STABLE_VERSION.match(version):
        return "stable"
    return None


def apk_name(version: str) -> str:
    return f"wenwen-wardrobe-v{version}.apk"


def verify_signature(manifest_bytes: bytes, sig_bytes: bytes,
                     public_key_spki_base64: str) -> None:
    try:
        signature = base64.b64decode(b"".join(sig_bytes.split()), validate=True)
    except Exception as exc:
        raise AssetMismatch(f"manifest.json.sig 不是合法 base64: {exc}")
    pem_lines = [public_key_spki_base64[i:i + 64]
                 for i in range(0, len(public_key_spki_base64), 64)]
    pem = ("-----BEGIN PUBLIC KEY-----\n" + "\n".join(pem_lines) +
           "\n-----END PUBLIC KEY-----\n")
    with tempfile.TemporaryDirectory() as tmp:
        pub = Path(tmp, "pub.pem")
        sig = Path(tmp, "sig.bin")
        manifest = Path(tmp, "manifest.json")
        pub.write_text(pem, encoding="ascii")
        sig.write_bytes(signature)
        manifest.write_bytes(manifest_bytes)
        result = subprocess.run(
            ["openssl", "pkeyutl", "-verify", "-pubin", "-inkey", str(pub),
             "-rawin", "-in", str(manifest), "-sigfile", str(sig)],
            capture_output=True, text=True)
    if result.returncode != 0:
        raise AssetMismatch(
            "manifest.json.sig 签名校验失败，清单与签名不是同一批")


def verify_assets(tag: str, manifest_bytes: bytes, sig_bytes: bytes,
                  apk_sha256: str, apk_size: int,
                  expected_channel: str | None = None,
                  public_key_spki_base64: str =
                  MANIFEST_PUBLIC_KEY_SPKI_BASE64) -> dict:
    """三件资产一致返回清单 dict，不一致抛 AssetMismatch。"""
    version = tag.removeprefix("v")
    channel = derived_channel(version)
    if channel is None:
        raise AssetMismatch(f"tag {tag} 版本格式不支持")
    if expected_channel is not None and expected_channel != channel:
        raise AssetMismatch(
            f"{tag} 是 {channel} 渠道版本，与期望渠道 {expected_channel} 不符，拒绝")
    try:
        manifest = json.loads(manifest_bytes.decode("utf-8"))
    except Exception as exc:
        raise AssetMismatch(f"manifest.json 解析失败: {exc}")
    if not isinstance(manifest, dict):
        raise AssetMismatch("manifest.json 不是 JSON 对象")
    checks = [
        ("schemaVersion", manifest.get("schemaVersion"), 1),
        ("packageName", manifest.get("packageName"), PACKAGE_NAME),
        ("channel", manifest.get("channel"), channel),
        ("versionName", manifest.get("versionName"), version),
        ("versionCode", manifest.get("versionCode"), version_code(version)),
        ("apkSize", manifest.get("apkSize"), apk_size),
        ("sha256", manifest.get("sha256"), apk_sha256.lower()),
    ]
    for field, actual, expected in checks:
        if actual != expected or isinstance(actual, bool):
            raise AssetMismatch(
                f"清单 {field}={actual!r} 与期望 {expected!r} 不一致，"
                "资产不是同一批")
    apk_url = manifest.get("apkUrl")
    expected_suffix = f"/v{version}/{apk_name(version)}"
    if not isinstance(apk_url, str) or not apk_url.endswith(expected_suffix):
        raise AssetMismatch(
            f"清单 apkUrl={apk_url!r} 未指向 {expected_suffix}")
    verify_signature(manifest_bytes, sig_bytes, public_key_spki_base64)
    return manifest


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--tag", required=True)
    parser.add_argument("--dir", help="含 APK、manifest.json、manifest.json.sig 的目录")
    parser.add_argument("--manifest", help="清单文件（与 --sig/--apk-digest/--apk-size 同用）")
    parser.add_argument("--sig", help="清单签名文件")
    parser.add_argument("--apk-digest", help="APK 的 sha256:<hex>（GitHub 资产 API digest）")
    parser.add_argument("--apk-size", type=int, help="APK 字节数（GitHub 资产 API size）")
    parser.add_argument("--expected-channel", choices=("test", "stable"),
                        help="期望渠道；自动发版链路传 test 强制防写 stable")
    parser.add_argument("--public-key-spki-base64",
                        default=MANIFEST_PUBLIC_KEY_SPKI_BASE64,
                        help="仅自测注入测试公钥用，生产不传")
    args = parser.parse_args()
    version = args.tag.removeprefix("v")
    try:
        if args.dir:
            directory = Path(args.dir)
            apk = directory / apk_name(version)
            manifest_bytes = (directory / "manifest.json").read_bytes()
            sig_bytes = (directory / "manifest.json.sig").read_bytes()
            apk_bytes = apk.read_bytes()
            apk_sha256 = hashlib.sha256(apk_bytes).hexdigest()
            apk_size = len(apk_bytes)
        elif args.manifest and args.sig and args.apk_digest and args.apk_size is not None:
            manifest_bytes = Path(args.manifest).read_bytes()
            sig_bytes = Path(args.sig).read_bytes()
            if not args.apk_digest.startswith("sha256:"):
                raise AssetMismatch(f"APK digest 格式不支持: {args.apk_digest!r}")
            apk_sha256 = args.apk_digest.removeprefix("sha256:")
            apk_size = args.apk_size
        else:
            parser.error("需要 --dir，或 --manifest/--sig/--apk-digest/--apk-size 全套")
        manifest = verify_assets(
            args.tag, manifest_bytes, sig_bytes, apk_sha256, apk_size,
            expected_channel=args.expected_channel,
            public_key_spki_base64=args.public_key_spki_base64)
    except AssetMismatch as exc:
        print(f"资产不一致: {exc}", file=sys.stderr)
        return 1
    except OSError as exc:
        print(f"资产读取失败: {exc}", file=sys.stderr)
        return 1
    print(f"资产一致: {args.tag} channel={manifest['channel']} "
          f"versionCode={manifest['versionCode']} sha256={apk_sha256[:12]}…")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
