#!/usr/bin/env python3
"""从 GitHub Releases API 输出筛「资产完整且一致」的 tag（Issue #285）。

detect 用它生成完整 Release 列表。完整口径与 release.yml 跳过构建、
publish-update-channel.sh 同步渠道前完全一致（共用
verify-release-assets.py）：非草稿、精确 APK 名
wenwen-wardrobe-<tag>.apk、manifest.json、manifest.json.sig 三件齐，
且清单字段、渠道、versionCode、APK sha256/大小、Ed25519 签名
全部对得上。clobber 中途失败留下的新旧混批资产名字齐但哈希对不上，
在这里判不完整，下一次运行重新纳入补齐，不会被当完整永久跳过。

输入：gh api repos/<owner>/<repo>/releases --paginate --jq '.[]'
的逐行 JSON（NDJSON），从 stdin 或 --input 文件读。
输出：一行一个完整 tag。

清单/签名下载失败（网络等暂时问题）直接报错退出，让 detect 本轮
失败、下轮重试；绝不把读不到误判成不完整去覆盖重打已发布 APK。
资产确定性不一致（哈希/签名/字段对不上）才判不完整并在 stderr 说明。
APK 本体不下载：用资产 API 的 digest/size 与清单核对；digest 缺失
时才下载 APK 本体算哈希。
"""
import argparse
import hashlib
import importlib.util
import json
import sys
import urllib.request
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "verify_release_assets",
    Path(__file__).with_name("verify-release-assets.py"))
verify = importlib.util.module_from_spec(spec)
spec.loader.exec_module(verify)


def fetch(url: str) -> bytes:
    request = urllib.request.Request(
        url, headers={"User-Agent": "wenwen-wardrobe-auto-release"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read()


def complete_tag(release: dict, fetch_bytes=fetch,
                 public_key_spki_base64: str =
                 verify.MANIFEST_PUBLIC_KEY_SPKI_BASE64) -> str | None:
    """完整且一致返回 tag，否则返回 None 并在 stderr 说明原因。

    下载失败抛 OSError，由调用方决定整轮失败，不在此吞掉。
    """
    tag = release.get("tag_name", "")
    version = tag.removeprefix("v")
    if release.get("draft"):
        print(f"{tag}: 草稿 Release，不算完整", file=sys.stderr)
        return None
    assets = {a.get("name"): a for a in release.get("assets", [])}
    apk_asset = assets.get(verify.apk_name(version))
    manifest_asset = assets.get("manifest.json")
    sig_asset = assets.get("manifest.json.sig")
    if not apk_asset or not manifest_asset or not sig_asset:
        print(f"{tag}: 资产不齐（需 {verify.apk_name(version)}、"
              "manifest.json、manifest.json.sig）", file=sys.stderr)
        return None
    manifest_bytes = fetch_bytes(manifest_asset["browser_download_url"])
    sig_bytes = fetch_bytes(sig_asset["browser_download_url"])
    digest = apk_asset.get("digest") or ""
    if digest.startswith("sha256:"):
        apk_sha256 = digest.removeprefix("sha256:")
        apk_size = apk_asset.get("size")
    else:
        apk_bytes = fetch_bytes(apk_asset["browser_download_url"])
        apk_sha256 = hashlib.sha256(apk_bytes).hexdigest()
        apk_size = len(apk_bytes)
    try:
        verify.verify_assets(tag, manifest_bytes, sig_bytes, apk_sha256,
                             apk_size,
                             public_key_spki_base64=public_key_spki_base64)
    except verify.AssetMismatch as exc:
        print(f"{tag}: 资产不一致，判不完整待补齐: {exc}", file=sys.stderr)
        return None
    return tag


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", help="NDJSON 文件；缺省读 stdin")
    parser.add_argument("--public-key-spki-base64",
                        default=verify.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
                        help="仅自测注入测试公钥用，生产不传")
    args = parser.parse_args()
    raw = (Path(args.input).read_text(encoding="utf-8")
           if args.input else sys.stdin.read())
    for line in raw.splitlines():
        if not line.strip():
            continue
        release = json.loads(line)
        try:
            tag = complete_tag(
                release,
                public_key_spki_base64=args.public_key_spki_base64)
        except OSError as exc:
            print(f"下载 {release.get('tag_name')} 清单/签名失败，"
                  f"本轮检测失败不误判不完整: {exc}", file=sys.stderr)
            return 1
        if tag:
            print(tag)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
