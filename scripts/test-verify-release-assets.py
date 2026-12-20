#!/usr/bin/env python3
"""verify-release-assets.py 与 list-complete-releases.py 自测（Issue #285）。

终审 P1：clobber 中途失败的新旧混批资产名字齐但哈希对不上，
不得被当完整。P2：detect 与 release.yml 的 APK 完整性条件一致
（精确 APK 名、非草稿、清单/签名/哈希全对）。
"""
import base64
import hashlib
import importlib.util
import json
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def load(name, filename):
    spec = importlib.util.spec_from_file_location(
        name, Path(__file__).with_name(filename))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


verify = load("verify_release_assets", "verify-release-assets.py")
complete = load("list_complete_releases", "list-complete-releases.py")

failed = 0


def check(name, ok, detail=""):
    global failed
    print(f"{'PASS' if ok else 'FAIL'} {name}: {detail}")
    failed += 0 if ok else 1


# 脚本内公钥必须与 App 内置公钥同一把，防两处漂移。
kt = (ROOT / "app/src/main/java/com/wenwen/wardrobe/update/"
      "UpdateManifest.kt").read_text(encoding="utf-8")
check("公钥与 App 内置一致",
      verify.MANIFEST_PUBLIC_KEY_SPKI_BASE64 in kt)

with tempfile.TemporaryDirectory() as tmp:
    tmp = Path(tmp)
    subprocess.run(["openssl", "genpkey", "-algorithm", "ed25519",
                    "-out", str(tmp / "key.pem")],
                   check=True, capture_output=True)
    pub_der = subprocess.run(
        ["openssl", "pkey", "-in", str(tmp / "key.pem"), "-pubout",
         "-outform", "DER"], check=True, capture_output=True).stdout
    pub_b64 = base64.b64encode(pub_der).decode()

    def sign(manifest_bytes):
        (tmp / "m.json").write_bytes(manifest_bytes)
        subprocess.run(
            ["openssl", "pkeyutl", "-sign", "-inkey", str(tmp / "key.pem"),
             "-rawin", "-in", str(tmp / "m.json"),
             "-out", str(tmp / "m.sig.bin")],
            check=True, capture_output=True)
        return base64.b64encode((tmp / "m.sig.bin").read_bytes()) + b"\n"

    def make_assets(version="0.1.0-test.32", channel="test", code=100320,
                    apk=b"fake-apk-bytes", manifest_overrides=None):
        manifest = {
            "schemaVersion": 1,
            "packageName": "com.wenwen.wardrobe",
            "channel": channel,
            "versionName": version,
            "versionCode": code,
            "minSdk": 33,
            "apkUrl": "https://github.com/song0333/wenwen-wardrobe-updates"
                      f"/releases/download/v{version}/"
                      f"wenwen-wardrobe-v{version}.apk",
            "apkSize": len(apk),
            "sha256": hashlib.sha256(apk).hexdigest(),
            "releaseNotes": "说明",
            "publishedAt": "2026-12-20T00:00:00Z",
            "mandatory": False,
        }
        manifest.update(manifest_overrides or {})
        manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2)
                          + "\n").encode()
        return apk, manifest_bytes, sign(manifest_bytes)

    def verdict(tag, apk, manifest_bytes, sig_bytes, expected=None):
        try:
            verify.verify_assets(
                tag, manifest_bytes, sig_bytes,
                hashlib.sha256(apk).hexdigest(), len(apk),
                expected_channel=expected, public_key_spki_base64=pub_b64)
            return True
        except verify.AssetMismatch:
            return False

    apk, manifest, sig = make_assets()
    check("一致资产通过", verdict("v0.1.0-test.32", apk, manifest, sig, "test"))
    # clobber 半成品：APK 已换新、清单还是旧批，哈希对不上。
    check("clobber 混批哈希不一致拒绝",
          not verdict("v0.1.0-test.32", b"new-apk", manifest, sig, "test"))
    check("大小不一致拒绝",
          not verdict("v0.1.0-test.32", apk + b"x", manifest, sig, "test"))
    # 自动链路强制 test：清单写 stable 拒绝（哪怕签名有效）。
    apk_s, manifest_s, sig_s = make_assets(channel="stable")
    check("test 版清单写 stable 拒绝",
          not verdict("v0.1.0-test.32", apk_s, manifest_s, sig_s, "test"))
    check("期望渠道不符拒绝",
          not verdict("v0.1.0-test.32", apk, manifest, sig, "stable"))
    # 稳定版清单进 test 同样拒绝（渠道与版本类型绑定）。
    apk_v, manifest_v, sig_v = make_assets(
        version="0.1.0", channel="test", code=100999)
    check("稳定版清单写 test 拒绝",
          not verdict("v0.1.0", apk_v, manifest_v, sig_v))
    apk_v, manifest_v, sig_v = make_assets(
        version="0.1.0", channel="stable", code=100999)
    check("稳定版一致资产通过", verdict("v0.1.0", apk_v, manifest_v, sig_v))
    # versionCode 与 tag 推导不一致拒绝（同 code 异名类问题源头）。
    apk_c, manifest_c, sig_c = make_assets(code=100330)
    check("versionCode 推导不一致拒绝",
          not verdict("v0.1.0-test.32", apk_c, manifest_c, sig_c, "test"))
    # 清单被改、签名没跟上拒绝。
    tampered = manifest.replace(b"100320", b"100321")
    check("签名与清单不配拒绝",
          not verdict("v0.1.0-test.32", apk, tampered, sig, "test"))
    # 历史例外 test.4.1 实际 code 100 不误判。
    apk_l, manifest_l, sig_l = make_assets(
        version="0.1.0-test.4.1", code=100)
    check("历史 test.4.1 code 例外通过",
          verdict("v0.1.0-test.4.1", apk_l, manifest_l, sig_l, "test"))

    # list-complete-releases：同一口径筛完整 Release。
    files = {}

    def release(tag, apk_bytes, manifest_bytes, sig_bytes, draft=False,
                apk_asset_name=None, digest=True):
        version = tag.removeprefix("v")
        names = {
            apk_asset_name or f"wenwen-wardrobe-v{version}.apk": apk_bytes,
            "manifest.json": manifest_bytes,
            "manifest.json.sig": sig_bytes,
        }
        assets = []
        for name, data in names.items():
            url = f"file:///{tag}/{name}"
            files[url] = data
            asset = {"name": name, "size": len(data),
                     "browser_download_url": url}
            if digest:
                asset["digest"] = "sha256:" + hashlib.sha256(data).hexdigest()
            assets.append(asset)
        return {"tag_name": tag, "draft": draft, "assets": assets}

    def fetch(url):
        return files[url]

    good = release("v0.1.0-test.32", apk, manifest, sig)
    check("完整一致 Release 入选",
          complete.complete_tag(good, fetch, pub_b64) == "v0.1.0-test.32")
    mixed = release("v0.1.0-test.32", b"clobbered-new-apk", manifest, sig)
    check("clobber 混批 Release 不入选",
          complete.complete_tag(mixed, fetch, pub_b64) is None)
    draft = release("v0.1.0-test.32", apk, manifest, sig, draft=True)
    check("草稿 Release 不入选",
          complete.complete_tag(draft, fetch, pub_b64) is None)
    wrong_name = release("v0.1.0-test.32", apk, manifest, sig,
                         apk_asset_name="wenwen-wardrobe.apk")
    check("APK 名不精确不入选（与 release.yml 同口径）",
          complete.complete_tag(wrong_name, fetch, pub_b64) is None)
    no_digest = release("v0.1.0-test.32", apk, manifest, sig, digest=False)
    check("无 digest 时下载 APK 本体核对",
          complete.complete_tag(no_digest, fetch, pub_b64)
          == "v0.1.0-test.32")
    stable_manifest = release("v0.1.0-test.32", apk_s, manifest_s, sig_s)
    check("test tag 配 stable 清单不入选",
          complete.complete_tag(stable_manifest, fetch, pub_b64) is None)
    # 批次标识：complete_release 带清单原文哈希，detect 比对
    # 源码/更新仓同版本是否同批；旧批次清单哈希不同可识别。
    # 同 tag 的假资产 URL 被上面几个用例覆盖过，重新登记一份。
    good = release("v0.1.0-test.32", apk, manifest, sig)
    result = complete.complete_release(good, fetch, pub_b64)
    check("完整 Release 带清单批次哈希",
          result == ("v0.1.0-test.32",
                     hashlib.sha256(manifest).hexdigest()), result)
    apk2, manifest2, sig2 = make_assets(apk=b"rebuilt-apk-bytes")
    rebuilt = release("v0.1.0-test.32", apk2, manifest2, sig2)
    result2 = complete.complete_release(rebuilt, fetch, pub_b64)
    check("重打新批次清单哈希不同",
          result2 is not None and result2[1] != result[1], result2)
    # --repo 分页读 Release 列表：满页继续翻、短页停。
    pages = {1: [{"tag_name": f"v{i}"} for i in range(100)],
             2: [{"tag_name": "v-last"}]}
    got = complete.fetch_releases(
        "song0333/wenwen-wardrobe-updates",
        fetch_json=lambda url, bearer: pages[int(url.rsplit("page=", 1)[1])])
    check("更新仓 Release 分页读全",
          len(got) == 101 and got[-1]["tag_name"] == "v-last", len(got))

    def bad_token(url, bearer):
        if bearer:
            raise OSError("403 令牌权限不对")
        return [{"tag_name": "v0.1.0-test.31"}]

    got = complete.fetch_releases(
        "song0333/wenwen-wardrobe-updates", token="bad-token",
        fetch_json=bad_token)
    check("令牌读失败退回匿名读公开仓",
          got == [{"tag_name": "v0.1.0-test.31"}], got)

raise SystemExit(1 if failed else 0)
