#!/usr/bin/env python3
"""从 CHANGELOG.md 检测是否需要自动发版（Issue #285）。

规则：
- 候选版本是「未发布」之后、第一个稳定版标题之前的版本标题。
  首候选是稳定版时一律不自动发（稳定版保留手动打 tag，防误发
  朋友机 stable 渠道）；稳定版标题之后的旧测试版也不再补发，
  避免稳定版之后倒退发旧测试版。生产入口 decide_all 与 decide
  共用这道门禁。
- 只有测试版（-test.N 或 -test.N.M）允许自动发版。
- 新 tag 只打大于所有已有测试 tag 的版本，versionCode 只增不减。
- 断点补齐：tag 已存在但源码 Release 不完整（缺件或资产不一致），
  或 Release 完整但 test 渠道 versionCode 还没跟上，都重新纳入
  本次待发列表。低版本构建失败、高版本先同步渠道把渠道推过它时，
  低版本仍重新纳入补齐源码与更新仓 Release（渠道清单防倒退不动），
  不会因为渠道已越过被永久漏发。标题标草稿/未发布的版本永不
  自动发，避免把历史草稿翻出来。
- 更新仓逐版完整性：源码 Release 完整不等于同步完成。低版同步
  更新仓失败、高版先把渠道推进后，只看渠道 versionCode 会让
  低版退出补齐集、更新仓永远缺这一版。所以 detect 同时查更新仓
  逐版完整列表：更新仓缺版/不完整，或更新仓清单批次与源码仓
  不一致（旧资产自洽但与源码新批次失配），不论渠道是否已越过
  都重新纳入补同步。
- 渠道清单读不到（channel_code 未知）时，最新一个完整版本也纳入
  做渠道补同步检查：同步脚本以克隆到的更新仓为准，已同步则无操作。
  不因一次渠道读失败漏掉完整 Release 的渠道同步，也不把全部
  历史完整版本都纳入重跑。
- 渠道清单批次核对：同版换批（源码重打、更新仓资产已 clobber
  成新批次）后渠道清单提交失败时，源码与更新仓同为新批次、
  渠道 versionCode 也等于本版，只看 versionCode 会退出补齐集，
  渠道旧清单永远指向已被覆盖掉的旧 APK。所以渠道清单原文
  哈希（channel_manifest_digest）与源码批次失配、且渠道
  versionCode 正是本版时，重新纳入补同步把渠道清单换新批。
- 每个待发 tag 绑定它自己的提交：已有 tag 用 tag 指向的提交，
  新 tag 用该版本标题首次进入 CHANGELOG 的提交。补发旧版不会
  把旧版本号打到当前提交上，代码与更新日志不失配。找不到引入
  提交时直接报错，不回退到当前提交凑数。

用法：
  detect-release-version.py [--changelog CHANGELOG.md]
      [--tags-file tags.txt] [--releases-file complete-releases.txt]
      [--updates-releases-file updates-complete-releases.txt]
      [--channel-code 100310]
      [--channel-manifest-digest sha256:<hex>] [--resolve-commits]
  releases-file 一行一个「Release 资产齐全」的 tag，可带清单原文
  哈希「tag sha256:<hex>」供源码/更新仓批次比对；不给则按旧口径
  只看 tag。updates-releases-file 同格式，是更新仓的完整列表。
  channel-code 是 test 渠道当前 versionCode，读不到时
  不给（未知），绝不传 0 冒充渠道为空。channel-manifest-digest
  是渠道清单文件原文哈希，与 channel-code 同读同传，读不到
  渠道时两个都不给。
输出 key=value 行，供 GitHub Actions 写入 GITHUB_OUTPUT：
  should_release=true|false
  version / tag：待发列表第一个（升序），无待发时为空
  tags_json=["v0.1.0-test.32", ...]
  matrix_json=[{"tag": "v0.1.0-test.32", "sha": "..."}, ...]
      （--resolve-commits 时 sha 为绑定提交，否则为空字符串）
  reason=中文原因
"""
import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

HEADING = re.compile(
    r"^## v(\d+\.\d+\.\d+(?:-test\.\d+(?:\.\d)?)?)(?:（([^）]*)）)?\s*$",
    re.MULTILINE)
TEST_VERSION = re.compile(r"^(\d+)\.(\d+)\.(\d+)-test\.(\d+)(?:\.(\d))?$")


def candidate_versions(changelog: str) -> list[str]:
    """只认「未发布」标题之后的版本标题；没有未发布区块则无候选。"""
    marker = re.search(r"^## 未发布\s*$", changelog, re.MULTILINE)
    if not marker:
        return []
    return [version for version, note in HEADING.findall(changelog[marker.end():])
            if "草稿" not in note and "未发布" not in note]


def candidate_version(changelog: str) -> str | None:
    versions = candidate_versions(changelog)
    return versions[0] if versions else None


def version_code(version: str) -> int | None:
    match = TEST_VERSION.match(version)
    if not match:
        return None
    major, minor, patch, test_n, sub = match.groups()
    base = int(major) * 10000 + int(minor) * 100 + int(patch)
    return base * 1000 + int(test_n) * 10 + int(sub or 0)


def eligible_test_versions(changelog: str) -> list[str]:
    """稳定版门禁：扫描到第一个稳定版标题为止（不含），其后全截断。

    首候选是稳定版时返回空，与 decide 的稳定版拒绝口径一致；
    decide_all 不得绕过这道门禁去发稳定版标题下面的旧测试版。
    """
    versions = []
    for version in candidate_versions(changelog):
        if not TEST_VERSION.match(version):
            break
        versions.append(version)
    return versions


def decide(changelog: str, existing_tags: set[str]) -> dict:
    version = candidate_version(changelog)
    if version is None:
        return {"should_release": "false", "version": "", "tag": "",
                "reason": "CHANGELOG 没有版本标题，跳过"}
    tag = f"v{version}"
    if not TEST_VERSION.match(version):
        return {"should_release": "false", "version": version, "tag": tag,
                "reason": f"{tag} 是稳定版，保留手动打 tag，不自动发朋友机渠道"}
    if tag in existing_tags:
        return {"should_release": "false", "version": version, "tag": tag,
                "reason": f"{tag} 已发布，跳过不重复发版"}
    code = version_code(version)
    newer = [t for t in existing_tags
             if (c := version_code(t.removeprefix("v"))) is not None and c >= code]
    if newer:
        return {"should_release": "false", "version": version, "tag": tag,
                "reason": f"已有更高或相同版本 tag {sorted(newer)[-1]}，拒绝倒退发版"}
    return {"should_release": "true", "version": version, "tag": tag,
            "reason": f"{tag} 是未发布的新测试版，自动发版"}


def _normalize_complete(complete) -> dict[str, str | None] | None:
    """完整列表统一成 tag 到清单哈希（未知为 None）的 dict。"""
    if complete is None:
        return None
    if isinstance(complete, dict):
        return complete
    return {tag: None for tag in complete}


def decide_all(changelog: str, existing_tags: set[str],
               complete_releases=None,
               channel_code: int | None = None,
               updates_complete_releases=None,
               channel_manifest_digest: str | None = None) -> dict:
    """返回所有待自动发版/补齐的测试版 tag（versionCode 升序）。

    纳入条件（满足其一）：
    - 新版本：无 tag，且大于已有最高测试 tag（防倒退）。detect
      随后把全部待发 tag 一次打齐（见 create-pending-tags.sh），
      某版构建失败时 tag 已在，下轮按半成品补齐，不会被高版
      渠道越过后因无 tag 被防倒退规则永久挡住；
    - 半成品补齐：有 tag 但源码 Release 不完整（complete_releases
      给定时判断），不论渠道是否已越过它都补齐；
    - 更新仓补同步：更新仓逐版完整列表（updates_complete_releases
      给定时判断）里缺这一版/不完整，或更新仓清单批次与源码仓
      不一致，不论渠道是否已越过都补齐。低版同步失败、高版先把
      渠道推进时，低版靠这条留在补齐集里，不永久缺版；
    - 渠道补同步：Release 已完整，但渠道 versionCode 小于本版；
      渠道未知时只纳入最新完整版本做补同步检查；
    - 渠道批次补同步：渠道 versionCode 等于本版，但渠道清单
      原文哈希与源码批次失配（同版换批后渠道清单提交失败），
      重新纳入把渠道清单换到新批次，不退出补齐集。
    并发组丢弃排队运行、构建中途失败、渠道同步失败，都会在
    下一次运行被这里重新纳入，不依赖每次合入都得到一次运行。
    """
    complete_releases = _normalize_complete(complete_releases)
    updates_complete_releases = _normalize_complete(
        updates_complete_releases)
    codes = [c for t in existing_tags
             if (c := version_code(t.removeprefix("v"))) is not None]
    floor = max(codes, default=-1)
    pending = []
    for version in eligible_test_versions(changelog):
        code = version_code(version)
        tag = f"v{version}"
        if tag not in existing_tags:
            if code > floor:
                pending.append((code, tag))
        elif complete_releases is not None and tag not in complete_releases:
            # 半成品不论渠道是否已越过都补齐：低版失败、高版先把
            # 渠道推过去时，低版靠这条补齐 Release，不永久漏发。
            # 渠道清单由同步脚本防倒退，不会被旧版覆盖回去。
            pending.append((code, tag))
        elif (updates_complete_releases is not None
              and (tag not in updates_complete_releases
                   or (complete_releases is not None
                       and complete_releases.get(tag)
                       and updates_complete_releases.get(tag)
                       and complete_releases[tag]
                       != updates_complete_releases[tag]))):
            # 源码完整但更新仓缺版/不完整/旧批次：同步没完成。
            # 渠道已被高版推进也不能退出补齐集，否则更新仓
            # 永远缺这一版（终审 P1）。
            pending.append((code, tag))
        elif (complete_releases is not None and channel_code is not None
              and code == channel_code and channel_manifest_digest
              and complete_releases.get(tag) != channel_manifest_digest):
            # 同版换批渠道清单提交失败（Wangmin P1）：源码与
            # 更新仓已同为新批次、渠道 versionCode 也等于本版，
            # 但渠道清单还是旧批次，指向已被 clobber 掉的旧
            # APK。只看 versionCode 会退出补齐集永久失配；
            # 渠道批次与源码失配（或源码批次未知无法核对）时
            # 重新纳入补同步。渠道已被更高版本推进时 code 小于
            # channel_code 不走这里，低版不被拉回。
            pending.append((code, tag))
        elif (complete_releases is not None and channel_code is not None
              and code > channel_code):
            pending.append((code, tag))
    if channel_code is None and complete_releases is not None:
        # 渠道读不到不等于已同步：最新完整版本纳入补同步检查，
        # 同步脚本克隆更新仓核对，已同步无操作。只纳入最新一个，
        # 不把全部历史完整版本重跑一遍。
        eligible = [(version_code(v), f"v{v}")
                    for v in eligible_test_versions(changelog)]
        if eligible:
            code, tag = max(eligible)
            if tag in existing_tags and tag in complete_releases:
                pending.append((code, tag))
    tags = [tag for _, tag in sorted(set(pending))]
    if tags:
        reason = f"待自动发版或补齐 {', '.join(tags)}"
    elif candidate_version(changelog) is not None and not TEST_VERSION.match(
            candidate_version(changelog)):
        reason = decide(changelog, existing_tags)["reason"]
    elif eligible_test_versions(changelog):
        reason = "候选测试版均已发布且渠道已同步，跳过"
    else:
        reason = decide(changelog, existing_tags)["reason"]
    return {"should_release": "true" if tags else "false",
            "tags_json": json.dumps(tags),
            "tag": tags[0] if tags else "",
            "version": tags[0].removeprefix("v") if tags else "",
            "reason": reason}


def _git(*args: str) -> str:
    return subprocess.run(["git", *args], check=True,
                          capture_output=True, text=True).stdout


def resolve_tag_commit(tag: str, existing_tags: set[str],
                       changelog_path: str = "CHANGELOG.md") -> str:
    """待发 tag 绑定的提交：已有 tag 不移位，新 tag 用标题引入提交。"""
    if tag in existing_tags:
        return _git("rev-list", "-n", "1", tag).strip()
    version = tag.removeprefix("v")
    # -G 按行正则找标题增删的提交；test.32 不能误配 test.320，
    # 标题后必须是全角括号、空格或行尾。再逐个核对该提交的
    # CHANGELOG 里确实有这个标题，取最早一个，即引入提交。
    pattern = rf"^## v{re.escape(version)}([（ ]|$)"
    commits = _git("log", "--reverse", "--format=%H", "-G", pattern,
                   "--", changelog_path).split()
    heading = re.compile(rf"^## v{re.escape(version)}(?:（([^）]*)）)?\s*$",
                         re.MULTILINE)
    for sha in commits:
        try:
            text = _git("show", f"{sha}:{changelog_path}")
        except subprocess.CalledProcessError:
            continue
        # 草稿标题不算引入：版本先以草稿标题进入、后来去掉草稿标记
        # 才正式发布，tag 必须绑去掉草稿标记的提交，不绑草稿期提交。
        match = heading.search(text)
        if match and "草稿" not in (match.group(1) or "") \
                and "未发布" not in (match.group(1) or ""):
            return sha
    raise SystemExit(
        f"找不到 {tag} 版本标题进入 {changelog_path} 的提交，"
        "拒绝把 tag 打到当前提交上凑数；请检查历史是否完整（fetch-depth 0）")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--changelog", default="CHANGELOG.md")
    parser.add_argument("--tags-file", help="已有 tag 列表文件，一行一个；缺省读 stdin")
    parser.add_argument("--releases-file",
                        help="源码仓 Release 资产齐全的 tag 列表文件，"
                             "一行一个，可带 sha256:<清单哈希>")
    parser.add_argument("--updates-releases-file",
                        help="更新仓 Release 资产齐全的 tag 列表文件，"
                             "同 releases-file 格式")
    parser.add_argument("--channel-code", type=int,
                        help="test 渠道当前 versionCode；读不到时不要传")
    parser.add_argument("--channel-manifest-digest",
                        help="test 渠道清单原文 sha256（可带 sha256: 前缀）；"
                             "与 --channel-code 同读同传，读不到渠道时不要传")
    parser.add_argument("--resolve-commits", action="store_true",
                        help="为每个待发 tag 解析绑定提交，输出 matrix_json")
    args = parser.parse_args()
    changelog = Path(args.changelog).read_text(encoding="utf-8")
    raw = Path(args.tags_file).read_text(encoding="utf-8") if args.tags_file else sys.stdin.read()
    tags = {line.strip() for line in raw.splitlines() if line.strip()}
    def read_complete(path):
        if not path:
            return None
        complete = {}
        for line in Path(path).read_text(encoding="utf-8").splitlines():
            parts = line.split()
            if parts:
                digest = (parts[1].removeprefix("sha256:")
                          if len(parts) > 1 else None)
                complete[parts[0]] = digest
        return complete

    result = decide_all(
        changelog, tags, read_complete(args.releases_file),
        args.channel_code,
        updates_complete_releases=read_complete(args.updates_releases_file),
        channel_manifest_digest=(
            args.channel_manifest_digest.removeprefix("sha256:")
            if args.channel_manifest_digest else None))
    matrix = []
    for tag in json.loads(result["tags_json"]):
        sha = (resolve_tag_commit(tag, tags, args.changelog)
               if args.resolve_commits else "")
        matrix.append({"tag": tag, "sha": sha})
    # 无待发时放一个占位元素：GitHub Actions 空矩阵会报错，
    # 实际 job 由 should_release=false 门禁跳过，占位不会执行。
    result["matrix_json"] = json.dumps(matrix or [{"tag": "none", "sha": ""}])
    for key in ("should_release", "version", "tag", "tags_json",
                "matrix_json", "reason"):
        print(f"{key}={result[key]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
