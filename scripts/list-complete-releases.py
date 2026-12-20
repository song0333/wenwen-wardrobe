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
的逐行 JSON（NDJSON），从 stdin 或 --input 文件读；或 --repo
<owner>/<repo> 直接分页读 GitHub API（更新仓是公开仓，读它不
需要源码仓令牌；--token-env 指定的环境变量有值时带上令牌，
没有就匿名读，读失败报错让本轮重试，不误判不完整）。
输出：一行一个完整 tag。--with-manifest-digest 时每行
「tag sha256:<清单原文哈希>」，detect 用它比对源码仓与更新仓
同一版本是不是同一批资产：更新仓旧资产自洽但与源码新批次
失配时不算同步完成。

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
import os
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


def complete_release(release: dict, fetch_bytes=fetch,
                     public_key_spki_base64: str =
                     verify.MANIFEST_PUBLIC_KEY_SPKI_BASE64
                     ) -> tuple[str, str] | None:
    """完整且一致返回 (tag, 清单原文 sha256)，否则返回 None。

    清单哈希标识批次：源码仓与更新仓同版本清单哈希不同，说明
    更新仓还是旧批次（自洽但与源码失配），detect 据此重新纳入
    同步，渠道清单不会指向更新仓里不存在的那批 APK。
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
    return tag, hashlib.sha256(manifest_bytes).hexdigest()


def complete_tag(release: dict, fetch_bytes=fetch,
                 public_key_spki_base64: str =
                 verify.MANIFEST_PUBLIC_KEY_SPKI_BASE64) -> str | None:
    result = complete_release(release, fetch_bytes, public_key_spki_base64)
    return result[0] if result else None


def fetch_releases(repo: str, token: str = "", fetch_json=None) -> list[dict]:
    """分页读某仓全部 Release。读失败抛 OSError，整轮失败重试。

    更新仓是公开仓，令牌只是抬高 API 限额；令牌权限不对读
    失败时退回匿名读公开数据，不因令牌配错堵死整条发版链。
    匿名也读不到才整轮失败。
    """
    if fetch_json is None:
        def fetch_json(url, bearer):
            headers = {"User-Agent": "wenwen-wardrobe-auto-release",
                       "Accept": "application/vnd.github+json"}
            if bearer:
                headers["Authorization"] = f"Bearer {bearer}"
            request = urllib.request.Request(url, headers=headers)
            with urllib.request.urlopen(request, timeout=30) as response:
                return json.loads(response.read().decode("utf-8"))

    def collect(bearer):
        releases = []
        page = 1
        while True:
            batch = fetch_json(
                f"https://api.github.com/repos/{repo}/releases"
                f"?per_page=100&page={page}", bearer)
            if not isinstance(batch, list):
                raise OSError(
                    f"读 {repo} Release 列表返回不是数组: {batch!r}")
            releases.extend(batch)
            if len(batch) < 100:
                return releases
            page += 1

    try:
        return collect(token)
    except OSError:
        if not token:
            raise
        print(f"带令牌读 {repo} 失败，退回匿名读公开仓", file=sys.stderr)
        return collect("")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", help="NDJSON 文件；缺省读 stdin")
    parser.add_argument("--repo", help="直接读该仓 Release 列表，如 "
                                       "song0333/wenwen-wardrobe-updates")
    parser.add_argument("--token-env",
                        help="令牌所在环境变量名；无值时匿名读公开仓")
    parser.add_argument("--with-manifest-digest", action="store_true",
                        help="每行输出 tag 加清单原文 sha256，供批次比对")
    parser.add_argument("--public-key-spki-base64",
                        default=verify.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
                        help="仅自测注入测试公钥用，生产不传")
    args = parser.parse_args()
    if args.repo:
        token = os.environ.get(args.token_env, "") if args.token_env else ""
        try:
            releases = fetch_releases(args.repo, token)
        except OSError as exc:
            print(f"读 {args.repo} Release 列表失败，本轮检测失败"
                  f"不误判不完整: {exc}", file=sys.stderr)
            return 1
    else:
        raw = (Path(args.input).read_text(encoding="utf-8")
               if args.input else sys.stdin.read())
        releases = [json.loads(line) for line in raw.splitlines()
                    if line.strip()]
    for release in releases:
        try:
            result = complete_release(
                release,
                public_key_spki_base64=args.public_key_spki_base64)
        except OSError as exc:
            print(f"下载 {release.get('tag_name')} 清单/签名失败，"
                  f"本轮检测失败不误判不完整: {exc}", file=sys.stderr)
            return 1
        if result:
            tag, manifest_sha256 = result
            print(f"{tag} sha256:{manifest_sha256}"
                  if args.with_manifest_digest else tag)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
