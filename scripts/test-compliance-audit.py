#!/usr/bin/env python3
"""compliance-audit 自测（Issue #480/#506）：锚点、豁免与证据图链接。"""
import importlib.util, sys
from pathlib import Path
spec = importlib.util.spec_from_file_location(
    "audit", Path(__file__).parent / "compliance-audit.py")
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
fails = []
def eq(name, got, want):
    if got != want: fails.append(f"{name}: got={got} want={want}")
    else: print(f"PASS {name}")
H = "a" * 40
code = ["app/src/main/java/com/wenwen/wardrobe/ui/tryon/TryOnScreen.kt"]
docs = ["docs/PREFLIGHT.md", "scripts/preflight.py"]
def anchor(head=H, g="pass", l="pass", t="pass", p="screenshot"):
    return f"preflight-receipt: head={head} profile={p} gradle={g} lint={l} target-tests={t}"
eq("code-pass", m.audit_pr(H, anchor(), code)[0], True)
eq("code-exempt-blocked", m.audit_pr(H, anchor(g="exempt", l="exempt", t="exempt"), code)[0], False)
eq("code-missing-blocked", m.audit_pr(H, anchor(g="missing"), code)[0], False)
eq("stale-head-blocked", m.audit_pr(H, anchor(head="b"*40), code)[0], False)
eq("no-anchor-blocked", m.audit_pr(H, "已预检 profile=code head=" + H, code)[0], False)
eq("wrong-profile-blocked", m.audit_pr(H, anchor(p="docs"), code)[0], False)
eq("docs-exempt-pass", m.audit_pr(H, anchor(g="exempt", l="exempt", t="exempt", p="hotspot-full"), docs)[0], True)
# --- 证据图链接（#506）：注入假 HTTP/解析，不打网络 ---
B = "b" * 40
def img(ref): return f"![改后](https://raw.githubusercontent.com/song0333/wenwen-wardrobe/{ref}/app/src/test/screenshots/x-light.png)"
ok200 = lambda url: 200
never = lambda repo, ref: (_ for _ in ()).throw(AssertionError("不应解析"))
eq("img-head-sha-pass", m.audit_images(H, B, img(H[:12]), http_status=ok200, resolve=never)[0], [])
eq("img-base-sha-pass", m.audit_images(H, B, img(B[:12]), http_status=ok200, resolve=never)[0], [])
eq("img-fabricated-sha-blocked",
   len(m.audit_images(H, B, img(H[:7] + "12345"), http_status=ok200, resolve=never)[0]), 1)
eq("img-404-blocked",
   len(m.audit_images(H, B, img(H[:12]), http_status=lambda u: 404, resolve=never)[0]), 1)
eq("img-429-warn-not-blocked",
   m.audit_images(H, B, img(H[:12]), http_status=lambda u: 429, resolve=never)[0], [])
def boom(url): raise TimeoutError("t")
r = m.audit_images(H, B, img(H[:12]), http_status=boom, resolve=never)
eq("img-network-warn-not-blocked", (r[0], len(r[1])), ([], 1))
eq("img-unknown-commit-blocked",
   len(m.audit_images(H, B, img("c" * 12), http_status=ok200, resolve=lambda repo, ref: False)[0]), 1)
eq("img-resolvable-commit-pass",
   m.audit_images(H, B, img("c" * 12), http_status=ok200, resolve=lambda repo, ref: True)[0], [])
eq("img-in-audit-pr-blocked",
   m.audit_pr(H, anchor() + " " + img(H[:7] + "99999"), code, base=B,
              http_status=ok200, resolve=never)[0], False)
eq("img-branch-ref-unresolvable-blocked",
   len(m.audit_images(H, B, img("no-such-branch"), http_status=ok200, resolve=lambda repo, ref: False)[0]), 1)
eq("img-branch-ref-resolvable-pass",
   m.audit_images(H, B, img("main"), http_status=ok200, resolve=lambda repo, ref: True)[0], [])
# --- 回归守卫提醒（#662）：只 WARN 不拦 ---
known = {"R-01", "R-02"}
eq("reg-missing-section-warns", len(m.audit_regression("正文", code, known_ids=known)), 1)
eq("reg-exempt-pass",
   m.audit_regression("## 回归守卫\n不涉及行为回归，纯文案", code, known_ids=known), [])
eq("reg-template-comment-not-exempt",
   len(m.audit_regression("<!-- 纯文档写「不涉及行为回归」豁免 -->\n## 回归守卫\n- 清单编号：R-<编号>",
                          code, known_ids=known)), 1)
eq("reg-exempt-outside-section-warns",
   len(m.audit_regression("不涉及行为回归\n## 回归守卫\n- 守卫用例：某测试",
                          code, known_ids=known)), 1)
eq("reg-known-id-pass",
   m.audit_regression("## 回归守卫\n- 清单编号：R-01", code, known_ids=known), [])
eq("reg-unknown-id-warns",
   len(m.audit_regression("## 回归守卫\n- 清单编号：R-99", code, known_ids=known)), 1)
eq("reg-section-no-id-warns",
   len(m.audit_regression("## 回归守卫\n- 守卫用例：某测试", code, known_ids=known)), 1)
eq("reg-docs-only-no-warn", m.audit_regression("正文", docs, known_ids=known), [])
tpl = (Path(__file__).parent.parent / ".github" / "pull_request_template.md").read_text(encoding="utf-8")
eq("reg-actual-template-warns", len(m.audit_regression(tpl, code, known_ids=known)), 1)
eq("reg-unknown-id-with-placeholder-exempt-warns",
   len(m.audit_regression("## 回归守卫\n- 清单编号：R-99（或：不涉及行为回归，原因：）",
                          code, known_ids=known)), 1)
r = m.audit_pr(H, anchor(), code, known_ids=known)
eq("reg-empty-exempt-reason-warns",
   len(m.audit_regression("## 回归守卫\n不涉及行为回归，原因：", code, known_ids=known)), 1)
eq("reg-punct-only-exempt-warns",
   len(m.audit_regression("## 回归守卫\n不涉及行为回归。", code, known_ids=known)), 1)
eq("reg-bold-empty-exempt-warns",
   len(m.audit_regression("## 回归守卫\n**不涉及行为回归，原因：**", code, known_ids=known)), 1)
eq("reg-warn-not-blocked", (r[0], len(m.audit_pr.last_warnings)), (True, 1))
print("FAILURES:", fails) if fails else print("all compliance-audit self-tests PASS")
sys.exit(1 if fails else 0)
