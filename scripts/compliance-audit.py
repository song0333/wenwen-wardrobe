#!/usr/bin/env python3
"""合规审计（Issue #454/#480/#506）：开放 PR 预检锚点与证据图链接。

巡检每轮调用；任一 PR 不合规退出码 1 并输出 [BLOCKED]，合入前必须
审计通过。检查项（#480 机器锚点）：
PR 正文必须含 preflight 产出的机器锚点行：
  preflight-receipt: head=<全SHA> profile=<p> gradle=<pass|exempt>
                     lint=<pass|exempt> target-tests=<pass|exempt>
head 必须等于当前 head；按 PR 改动文件分类（与 preflight 同口径），
code 改动 gradle/lint/target-tests 必须 pass，docs-only 才许 exempt。
缺锚点、过期 head、code 谎报 exempt 一律 BLOCKED。
证据图（#506）：正文 raw.githubusercontent 图片链接的 ref 若为
7-40 位十六进制，必须是 head/base 真实前缀（前 7 位命中但后半截
编造直接 BLOCKED），或为可解析提交；链接实际请求须 200，
404/410 BLOCKED，429/5xx/超时/网络错误只 WARN 不误杀。
回归守卫（#662）：code 改动 PR 正文应有「回归守卫」段，写
docs/regression-from-real-use.md 清单编号（R-xx）或「不涉及行为
回归」豁免；缺段、缺编号、编号不在清单里只报 WARN 不拦合入，
拦截强度另经用户确认。
用法：python3 scripts/compliance-audit.py [--repo song0333/wenwen-wardrobe]
"""
import argparse
import importlib.util
import json
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

_spec = importlib.util.spec_from_file_location(
    "preflight", Path(__file__).parent / "preflight.py")
_preflight = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_preflight)
classify = _preflight.classify

ANCHOR_RE = re.compile(
    r"preflight-receipt:\s+head=([0-9a-f]{40})\s+profile=(\S+)\s+"
    r"gradle=(pass|exempt|missing)\s+lint=(pass|exempt|missing)\s+"
    r"target-tests=(pass|exempt|missing)")


RAW_IMG_RE = re.compile(
    r"https://raw\.githubusercontent\.com/([^/\s)\"]+)/([^/\s)\"]+)/"
    r"([^/\s)\"]+)/([^\s)\"]+?\.(?:png|jpe?g|webp|gif))", re.I)
HEX_REF_RE = re.compile(r"^[0-9a-f]{7,40}$")


def _http_status(url):
    """HEAD 请求返回状态码；网络错误抛异常。"""
    req = urllib.request.Request(url, method="HEAD",
                                 headers={"User-Agent": "wenwen-compliance-audit"})
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            return r.status
    except urllib.error.HTTPError as e:
        return e.code


def _resolve_commit(repo, ref):
    """经 gh 解析提交：True 可解析 / False 不存在 / None 网络或工具错误。"""
    out = subprocess.run(["gh", "api", f"repos/{repo}/commits/{ref}",
                          "--jq", ".sha"], capture_output=True, text=True)
    if out.returncode == 0 and out.stdout.strip():
        return True
    if "404" in out.stderr or "No commit found" in out.stderr:
        return False
    return None


def audit_images(head, base, body, repo="song0333/wenwen-wardrobe",
                 http_status=_http_status, resolve=_resolve_commit):
    """返回 (problems, warnings)。http_status/resolve 可注入供自测。"""
    problems, warnings, seen = [], [], set()
    for owner, name, ref, path in RAW_IMG_RE.findall(body or ""):
        url = f"https://raw.githubusercontent.com/{owner}/{name}/{ref}/{path}"
        if url in seen:
            continue
        seen.add(url)
        low = ref.lower()
        if HEX_REF_RE.match(low):
            if head.startswith(low) or (base and base.startswith(low)):
                pass
            elif low[:7] in (head[:7], (base or "")[:7]):
                problems.append(f"证据图链接提交号编造（前7位命中 head/base、"
                                f"全串非真实前缀）: {url}")
                continue
            else:
                r = resolve(f"{owner}/{name}", ref)
                if r is False:
                    problems.append(f"证据图链接提交不存在: {url}")
                    continue
                if r is None:
                    warnings.append(f"证据图提交解析网络错误，未拦截: {url}")
        else:
            # 非十六进制 ref（分支名等）也须可解析为提交（终审 P1）
            r = resolve(f"{owner}/{name}", ref)
            if r is False:
                problems.append(f"证据图链接 ref 不可解析: {url}")
                continue
            if r is None:
                warnings.append(f"证据图 ref 解析网络错误，未拦截: {url}")
        status = None
        for attempt in range(2):
            try:
                status = http_status(url)
            except Exception as e:  # 超时/DNS/连接错误不误杀
                status = None
                if attempt == 0:
                    time.sleep(1)
                    continue
                warnings.append(f"证据图请求网络错误（{type(e).__name__}），未拦截: {url}")
            if status == 200 or status in (404, 410):
                break
            if attempt == 0:
                time.sleep(1)
        if status in (404, 410):
            problems.append(f"证据图链接 {status}: {url}")
        elif status is not None and status != 200:
            warnings.append(f"证据图链接 HTTP {status}（限流/服务端），未拦截: {url}")
    return problems, warnings


REGRESSION_ID_RE = re.compile(r"\bR-(\d+)\b")


def known_regression_ids():
    """本地清单 docs/regression-from-real-use.md 里的编号集合；读不到返回空集。"""
    p = Path(__file__).parent.parent / "docs" / "regression-from-real-use.md"
    try:
        return {"R-" + n for n in REGRESSION_ID_RE.findall(
            p.read_text(encoding="utf-8"))}
    except OSError:
        return set()


def audit_regression(body, changed, known_ids=None):
    """回归守卫提醒（#662）：只返回 warnings，永不拦截。

    code 改动须有「回归守卫」段并写清单编号 R-xx 或「不涉及行为
    回归」豁免；编号不在清单里也提醒。docs-only 不提醒。
    """
    if not classify(changed)["code"]:
        return []
    # 剥 HTML 注释：模板注释本身含豁免句与段名，不能冒充已填写（终审 P1）
    text = re.sub(r"<!--.*?-->", "", body or "", flags=re.S)
    sec = re.search(r"^##\s*回归守卫\s*$(.*?)(?=^##\s|\Z)", text,
                    flags=re.M | re.S)
    if not sec:
        return ["缺「回归守卫」段：修 Bug 请写清单编号 R-xx 加守卫用例，"
                "或在该段写「不涉及行为回归」豁免（#662，只提醒不拦）"]
    section = sec.group(1)
    ids = {"R-" + n for n in REGRESSION_ID_RE.findall(section)}
    if not ids:
        # 豁免须是填了原因的实写行；模板占位（含 <编号> 或空原因）不算
        for line in section.splitlines():
            if "不涉及行为回归" not in line or "<" in line:
                continue
            rest = line.split("不涉及行为回归", 1)[1]
            rest = re.sub(r"^[\s，,:：）)]+", "", rest)
            rest = re.sub(r"^原因\s*[:：]\s*", "", rest)
            # 标点与 Markdown 格式标记不算原因，须剩实字（终审 P1）
            if re.search(r"[0-9A-Za-z\u4e00-\u9fff]", rest):
                return []
    if not ids:
        return ["「回归守卫」段缺清单编号 R-xx 或「不涉及行为回归」豁免"
                "（#662，只提醒不拦）"]
    known = known_regression_ids() if known_ids is None else known_ids
    unknown = sorted(ids - known) if known else []
    if unknown:
        return [f"回归编号 {unknown} 不在 docs/regression-from-real-use.md "
                "清单里，先登记新编号（#662，只提醒不拦）"]
    return []


def audit_pr(head, body, changed, base="", repo="song0333/wenwen-wardrobe",
             http_status=_http_status, resolve=_resolve_commit,
             known_ids=None):
    """返回 (ok, 原因列表)。changed 为 PR 改动文件路径列表。"""
    problems = []
    reg_warnings = audit_regression(body, changed, known_ids=known_ids)
    m = ANCHOR_RE.search(body or "")
    if not m:
        audit_pr.last_warnings = reg_warnings
        return False, ["缺 preflight-receipt 机器锚点行"]
    a_head, profile, gradle, lint, target = m.groups()
    if a_head != head:
        problems.append(f"锚点 head {a_head[:12]} != 当前 head {head[:12]}（过期）")
    scope = classify(changed)
    want_profile = ("hotspot-full" if scope["hotspot"] else
                    "screenshot" if scope["screenshot"] else
                    "code" if scope["code"] else "docs")
    if profile != want_profile:
        problems.append(f"锚点 profile={profile} != 实际分类 {want_profile}")
    if scope["code"]:
        for name, val in (("gradle", gradle), ("lint", lint),
                          ("target-tests", target)):
            if val != "pass":
                problems.append(f"code 改动 {name}={val}，必须 pass（docs-only 才许 exempt）")
    img_problems, img_warnings = audit_images(
        head, base, body, repo=repo, http_status=http_status, resolve=resolve)
    problems += img_problems
    audit_pr.last_warnings = reg_warnings + img_warnings
    return not problems, problems


audit_pr.last_warnings = []


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default="song0333/wenwen-wardrobe")
    ap.add_argument("--pr", type=int, help="只审计指定 PR")
    args = ap.parse_args()
    out = subprocess.run(
        ["gh", "pr", "list", "--repo", args.repo, "--state", "open",
         "--json", "number,title,headRefOid,baseRefOid,body,files"],
        capture_output=True, text=True)
    if out.returncode != 0:
        print(f"[BLOCKED] AUDIT_ERROR: gh 查询失败 {out.stderr.strip()[:200]}")
        return 2
    prs = json.loads(out.stdout)
    if args.pr:
        prs = [x for x in prs if x["number"] == args.pr]
    if not prs:
        print("compliance audit PASS: 无开放 PR")
        return 0
    bad = []
    for pr in prs:
        changed = [f["path"] for f in pr.get("files") or []]
        ok, problems = audit_pr(pr["headRefOid"], pr.get("body") or "", changed,
                                base=pr.get("baseRefOid") or "", repo=args.repo)
        print(f"PR #{pr['number']} head={pr['headRefOid'][:7]} "
              f"code={classify(changed)['code']} -> {'PASS' if ok else 'BLOCKED'}"
              + ("" if ok else "；" + "；".join(problems)))
        for w in audit_pr.last_warnings:
            print(f"PR #{pr['number']} [WARN] {w}")
        if not ok:
            bad.append(pr["number"])
    if bad:
        print(f"[BLOCKED] 不合规 PR: {bad}，补跑 --with-gradle 预检并把 "
              "preflight-receipt 锚点行更新进 PR 正文后重审，禁止合入")
        return 1
    print("compliance audit PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
