#!/usr/bin/env python3
"""detect-release-version.py 自测（Issue #285）。

覆盖生产入口 decide_all（main 实际调用的函数），不只测 decide：
稳定版门禁、漏发补齐、半成品补齐、渠道补同步、tag 绑定提交。
"""
import importlib.util
import json
import os
import subprocess
import tempfile
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "detect", Path(__file__).with_name("detect-release-version.py"))
detect = importlib.util.module_from_spec(spec)
spec.loader.exec_module(detect)

CHANGELOG = """# 文文衣橱更新记录

## 未发布

## v0.1.0-test.32（2026-12-21）

多了什么：
- 新功能说明足够长，满足发版日志长度门禁。

## v0.1.0-test.31（2026-12-20）

旧版。
"""

failed = 0


def check(name, ok, detail=""):
    global failed
    print(f"{'PASS' if ok else 'FAIL'} {name}: {detail}")
    failed += 0 if ok else 1


cases = [
    ("新测试版自动发", CHANGELOG, {"v0.1.0-test.31"}, "true"),
    ("已有 tag 跳过", CHANGELOG, {"v0.1.0-test.32", "v0.1.0-test.31"}, "false"),
    ("更高 tag 已存在拒绝倒退", CHANGELOG, {"v0.1.0-test.33"}, "false"),
    ("稳定版不自动发", CHANGELOG.replace("v0.1.0-test.32", "v0.1.0"), set(), "false"),
    ("无版本标题跳过", "# 更新记录\n\n## 未发布\n", set(), "false"),
    ("小序号测试版可发", CHANGELOG.replace("test.32", "test.31.1"),
     {"v0.1.0-test.31"}, "true"),
]
for name, changelog, tags, expected in cases:
    result = detect.decide(changelog, tags)
    check(name, result["should_release"] == expected, result)

# 漏发补齐升序 + 无未发布区块不发
multi = CHANGELOG.replace(
    "## v0.1.0-test.31",
    "## v0.1.0-test.33（2026-12-22）\n\n更新。\n\n## v0.1.0-test.31")
result = detect.decide_all(multi, {"v0.1.0-test.31"})
check("漏发补齐升序",
      result["tags_json"] == '["v0.1.0-test.32", "v0.1.0-test.33"]', result)
result = detect.decide_all(CHANGELOG.replace("## 未发布\n", ""), set())
check("无未发布区块不发", result["should_release"] == "false", result)

# 终审 P2：生产 decide_all 不得绕过首候选稳定版门禁。
# 首候选稳定版、其下有未打 tag 的测试版，一律不发。
stable_first = CHANGELOG.replace("## v0.1.0-test.32（2026-12-21）",
                                 "## v0.1.0（2026-12-21）")
result = detect.decide_all(stable_first, {"v0.1.0-test.30"})
check("decide_all 首候选稳定版不发其下测试版",
      result["should_release"] == "false" and result["tags_json"] == "[]"
      and "稳定版" in result["reason"], result)
# 稳定版在中间：只发稳定版之上的新测试版，其下旧测试版截断不补。
stable_mid = """# 记录

## 未发布

## v0.2.0-test.1（2026-12-23）

新版。

## v0.1.0（2026-12-21）

稳定版。

## v0.1.0-test.32（2026-12-21）

旧测试版。
"""
result = detect.decide_all(stable_mid, {"v0.1.0-test.31"})
check("decide_all 稳定版截断其下旧测试版",
      result["tags_json"] == '["v0.2.0-test.1"]', result)

# 终审 P1：半成品补齐。tag 已打但 Release 不齐、渠道还没越过它，
# 重新纳入；同批已齐但渠道落后的版本一并补同步。
result = detect.decide_all(
    multi, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.33"},
    channel_code=100310)
check("tag 在但 Release 不齐补齐",
      result["tags_json"] == '["v0.1.0-test.32", "v0.1.0-test.33"]', result)
# 终审 P1：低版构建失败、高版先把渠道推过它，低版半成品仍要
# 重新纳入补齐 Release，不能因渠道已越过永久漏发。渠道清单由
# 同步脚本防倒退，不会被补齐的旧版覆盖回去。
result = detect.decide_all(
    multi, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.33"},
    channel_code=100330)
check("失败低版被高版渠道越过仍补齐",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 标题标草稿的历史版本永不自动发（真实 CHANGELOG 的 test.3 草稿）。
draft = CHANGELOG + "\n## v0.1.0-test.3（草稿，未发布）\n\n草稿。\n"
result = detect.decide_all(
    draft, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.3"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_code=100320)
check("草稿标题不自动发", result["should_release"] == "false", result)
# Release 齐但渠道没跟上，重新纳入补同步；渠道已跟上则跳过。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_code=100310)
check("Release 齐但渠道落后补同步",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_code=100320)
check("Release 齐且渠道已同步跳过",
      result["should_release"] == "false", result)
# 终审 P2：渠道读不到（None）不冒充已同步，最新完整版本纳入
# 补同步检查（同步脚本克隆核对、已同步无操作），不漏同步。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_code=None)
check("渠道读失败最新完整版纳入补同步",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 渠道未知只纳入最新完整版，不把全部历史完整版本重跑。
result = detect.decide_all(
    multi, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32",
                       "v0.1.0-test.33"},
    channel_code=None)
check("渠道未知只纳入最新完整版",
      result["tags_json"] == '["v0.1.0-test.33"]', result)
# 终审 P1：低版源码完整但同步更新仓失败、高版先把渠道推进，
# 低版不能退出补齐集。只看渠道 versionCode 时 test.32 会被
# 判已同步永久缺版；查更新仓逐版完整性后重新纳入补同步。
result = detect.decide_all(
    multi, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32",
                       "v0.1.0-test.33"},
    channel_code=100330,
    updates_complete_releases={"v0.1.0-test.31", "v0.1.0-test.33"})
check("低版同步失败被高版渠道越过仍补齐更新仓",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 更新仓逐版都完整时不重复纳入，渠道已越过低版也安静跳过。
result = detect.decide_all(
    multi, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32",
                       "v0.1.0-test.33"},
    channel_code=100330,
    updates_complete_releases={"v0.1.0-test.31", "v0.1.0-test.32",
                               "v0.1.0-test.33"})
check("更新仓逐版完整不重复补齐",
      result["should_release"] == "false", result)
# 更新仓旧资产自洽但清单批次与源码失配：重新纳入补同步，
# 渠道清单不能指向更新仓不存在的那批 APK。
result = detect.decide_all(
    multi, {"v0.1.0-test.31", "v0.1.0-test.32", "v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.31": "a" * 64,
                       "v0.1.0-test.32": "b" * 64,
                       "v0.1.0-test.33": "c" * 64},
    channel_code=100330,
    updates_complete_releases={"v0.1.0-test.31": "a" * 64,
                               "v0.1.0-test.32": "d" * 64,
                               "v0.1.0-test.33": "c" * 64})
check("更新仓旧批次与源码失配补同步",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 同批清单哈希一致且渠道已同步：跳过。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31": "a" * 64,
                       "v0.1.0-test.32": "b" * 64},
    channel_code=100320,
    updates_complete_releases={"v0.1.0-test.31": "a" * 64,
                               "v0.1.0-test.32": "b" * 64})
check("源码更新仓同批且渠道同步跳过",
      result["should_release"] == "false", result)
# Wangmin P1：同版换批后渠道清单提交失败，源码与更新仓都已是
# 新批次、渠道 versionCode 也等于本版，只看 versionCode 会退出
# 补齐集，渠道旧清单永远指向已被 clobber 掉的旧 APK。detect
# 必须核对渠道清单批次哈希，失配重新纳入补同步。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31": "a" * 64,
                       "v0.1.0-test.32": "b" * 64},
    channel_code=100320,
    updates_complete_releases={"v0.1.0-test.31": "a" * 64,
                               "v0.1.0-test.32": "b" * 64},
    channel_manifest_digest="c" * 64)
check("同版换批渠道清单旧批次不退出补齐",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 渠道清单与源码同批：安静跳过，不重复同步。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31": "a" * 64,
                       "v0.1.0-test.32": "b" * 64},
    channel_code=100320,
    updates_complete_releases={"v0.1.0-test.31": "a" * 64,
                               "v0.1.0-test.32": "b" * 64},
    channel_manifest_digest="b" * 64)
check("渠道清单同批跳过", result["should_release"] == "false", result)
# 渠道已被更高版本推进时，渠道清单不是本版的，批次不同不把
# 低版拉回补齐集（低版资产同批已由更新仓批次核对覆盖）。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31": "a" * 64,
                       "v0.1.0-test.32": "b" * 64},
    channel_code=100330,
    updates_complete_releases={"v0.1.0-test.31": "a" * 64,
                               "v0.1.0-test.32": "b" * 64},
    channel_manifest_digest="d" * 64)
check("渠道已越过时批次差异不拉回低版",
      result["should_release"] == "false", result)
# 渠道批次已知但源码批次未知：无法核对同批，纳入补同步核对，
# 不猜已同步。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_code=100320,
    updates_complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_manifest_digest="b" * 64)
check("源码批次未知纳入渠道批次核对",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 最新版同步更新仓失败、渠道还没推进：纳入补同步。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.31", "v0.1.0-test.32"},
    complete_releases={"v0.1.0-test.31", "v0.1.0-test.32"},
    channel_code=100320,
    updates_complete_releases={"v0.1.0-test.31"})
check("最新版更新仓缺版补同步",
      result["tags_json"] == '["v0.1.0-test.32"]', result)
# 新 tag 倒退仍拒绝：无 tag 且低于已有最高 tag 不纳入。
result = detect.decide_all(
    CHANGELOG, {"v0.1.0-test.33"},
    complete_releases={"v0.1.0-test.33"}, channel_code=100330)
check("无 tag 旧版拒绝倒退补打",
      result["should_release"] == "false", result)

# 终审 P2：补发 tag 绑定版本标题引入提交，不绑当前提交。
with tempfile.TemporaryDirectory() as tmp:
    repo = Path(tmp)
    env = {**os.environ, "GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@t",
           "GIT_COMMITTER_NAME": "t", "GIT_COMMITTER_EMAIL": "t@t"}

    def git(*args):
        return subprocess.run(["git", *args], cwd=repo, env=env,
                              check=True, capture_output=True, text=True).stdout.strip()

    git("init", "-q", "-b", "main")
    (repo / "CHANGELOG.md").write_text(
        "# 记录\n\n## 未发布\n\n## v0.1.0-test.32（2026-12-21）\n\n甲。\n",
        encoding="utf-8")
    (repo / "code.txt").write_text("v32\n")
    git("add", ".")
    git("commit", "-qm", "test.32")
    sha32 = git("rev-parse", "HEAD")
    (repo / "CHANGELOG.md").write_text(
        "# 记录\n\n## 未发布\n\n## v0.1.0-test.33（2026-12-22）\n\n乙。\n\n"
        "## v0.1.0-test.32（2026-12-21）\n\n甲。\n", encoding="utf-8")
    (repo / "code.txt").write_text("v33\n")
    git("add", ".")
    git("commit", "-qm", "test.33")
    sha33 = git("rev-parse", "HEAD")
    cwd = os.getcwd()
    os.chdir(repo)
    try:
        got32 = detect.resolve_tag_commit("v0.1.0-test.32", set())
        got33 = detect.resolve_tag_commit("v0.1.0-test.33", set())
        check("补发 tag 绑引入提交", got32 == sha32 and got33 == sha33,
              f"32={got32[:7]} 期望{sha32[:7]} 33={got33[:7]} 期望{sha33[:7]}")
        # 已有 tag 不移位：tag 打在当前提交时以 tag 为准。
        git("tag", "v0.1.0-test.32")
        got = detect.resolve_tag_commit("v0.1.0-test.32", {"v0.1.0-test.32"})
        check("已有 tag 以 tag 提交为准", got == sha33, got[:7])
        # 找不到引入提交直接报错，不回退当前提交。
        try:
            detect.resolve_tag_commit("v0.1.0-test.99", set())
            check("找不到引入提交报错", False, "未报错")
        except SystemExit as exc:
            check("找不到引入提交报错", "拒绝" in str(exc), exc)
        # CLI 生产路径：matrix_json 带每版绑定提交。
        (repo / "tags.txt").write_text("")
        out = subprocess.run(
            ["python3", str(Path(__file__).with_name("detect-release-version.py")),
             "--tags-file", "tags.txt", "--resolve-commits"],
            cwd=repo, check=True, capture_output=True, text=True).stdout
        matrix = json.loads(dict(
            line.split("=", 1) for line in out.splitlines())["matrix_json"])
        check("CLI matrix_json 绑定提交",
              matrix == [{"tag": "v0.1.0-test.32", "sha": sha32},
                         {"tag": "v0.1.0-test.33", "sha": sha33}], matrix)
        # 终审 P2：草稿标题不绑提交。版本先以草稿标题进入、后来
        # 去掉草稿标记正式发布，tag 绑去掉标记的提交。
        (repo / "CHANGELOG.md").write_text(
            "# 记录\n\n## 未发布\n\n## v0.1.0-test.34（草稿，未发布）\n\n丙。\n\n"
            "## v0.1.0-test.33（2026-12-22）\n\n乙。\n",
            encoding="utf-8")
        (repo / "code.txt").write_text("v34-draft\n")
        git("add", ".")
        git("commit", "-qm", "test.34 draft")
        sha_draft = git("rev-parse", "HEAD")
        (repo / "CHANGELOG.md").write_text(
            "# 记录\n\n## 未发布\n\n## v0.1.0-test.34（2026-12-23）\n\n丙。\n\n"
            "## v0.1.0-test.33（2026-12-22）\n\n乙。\n",
            encoding="utf-8")
        (repo / "code.txt").write_text("v34\n")
        git("add", ".")
        git("commit", "-qm", "test.34")
        sha34 = git("rev-parse", "HEAD")
        got34 = detect.resolve_tag_commit("v0.1.0-test.34", set())
        check("草稿标题不绑提交绑去草稿提交",
              got34 == sha34 and got34 != sha_draft,
              f"got={got34[:7]} 期望{sha34[:7]} 草稿{sha_draft[:7]}")
    finally:
        os.chdir(cwd)

# CLI 无待发时 matrix_json 是占位元素（防 GitHub 空矩阵报错），
# should_release=false 保证占位腿不会执行。
with tempfile.TemporaryDirectory() as tmp:
    (Path(tmp) / "CHANGELOG.md").write_text(CHANGELOG, encoding="utf-8")
    (Path(tmp) / "tags.txt").write_text("v0.1.0-test.31\nv0.1.0-test.32\n")
    out = subprocess.run(
        ["python3", str(Path(__file__).with_name("detect-release-version.py")),
         "--tags-file", "tags.txt"],
        cwd=tmp, check=True, capture_output=True, text=True).stdout
    fields = dict(line.split("=", 1) for line in out.splitlines())
    check("无待发 matrix 占位",
          fields["should_release"] == "false"
          and json.loads(fields["matrix_json"]) == [{"tag": "none", "sha": ""}],
          fields)
    # CLI 生产路径：更新仓完整文件带清单哈希，低版缺版被纳入。
    (Path(tmp) / "releases.txt").write_text(
        f"v0.1.0-test.31 sha256:{'a' * 64}\n"
        f"v0.1.0-test.32 sha256:{'b' * 64}\n")
    (Path(tmp) / "updates.txt").write_text(
        f"v0.1.0-test.31 sha256:{'a' * 64}\n")
    out = subprocess.run(
        ["python3", str(Path(__file__).with_name("detect-release-version.py")),
         "--tags-file", "tags.txt", "--releases-file", "releases.txt",
         "--updates-releases-file", "updates.txt",
         "--channel-code", "100320"],
        cwd=tmp, check=True, capture_output=True, text=True).stdout
    fields = dict(line.split("=", 1) for line in out.splitlines())
    check("CLI 更新仓缺版纳入补齐",
          fields["tags_json"] == '["v0.1.0-test.32"]', fields)
    # CLI 生产路径：同版换批渠道清单提交失败，源码与更新仓同为
    # 新批次、渠道 versionCode 等于本版但渠道清单还是旧批次，
    # --channel-manifest-digest 失配必须重新纳入。
    (Path(tmp) / "updates.txt").write_text(
        f"v0.1.0-test.31 sha256:{'a' * 64}\n"
        f"v0.1.0-test.32 sha256:{'b' * 64}\n")
    out = subprocess.run(
        ["python3", str(Path(__file__).with_name("detect-release-version.py")),
         "--tags-file", "tags.txt", "--releases-file", "releases.txt",
         "--updates-releases-file", "updates.txt",
         "--channel-code", "100320",
         "--channel-manifest-digest", f"sha256:{'c' * 64}"],
        cwd=tmp, check=True, capture_output=True, text=True).stdout
    fields = dict(line.split("=", 1) for line in out.splitlines())
    check("CLI 渠道清单旧批次纳入补齐",
          fields["tags_json"] == '["v0.1.0-test.32"]', fields)

raise SystemExit(1 if failed else 0)
