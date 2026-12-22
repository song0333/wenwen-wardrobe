# 终审前自查清单（Issue #454）

开 PR 前逐项自查；终审抓到新类型 P1 当轮补一条。来源：2026-12-22
#456/#457/#458/#459 终审实抓沉淀。

## 绕过与证据
- [ ] receipt/锚点只证明记录不证明执行时，CI 是否实跑同一逻辑绑确切 head
- [ ] 校验只查关键词/存在性时，能否手工伪造结构完整通过
- [ ] 本地 hook 非强制时，强制层在哪、是否 required check
- [ ] 跳过/未评审不写通过；旧 head 结论不沿用；环境与冻结口径一致（locale/时区）

## 空输入与边界
- [ ] 空集合/空 checks/docs-only profile 是否自相矛盾（PASS 却 verify 失败）
- [ ] base==head、空 diff、缺文件、格式变化、None 值路径
- [ ] 删除/重命名/分页/并发/目标移动/旧产物复用等状态边界

## 失败报告
- [ ] 失败分类与实现一致，文档列的分类代码真产生
- [ ] 启动异常/OSError 转失败报告，不抛栈丢 receipt
- [ ] 修复命令真实可跑；失败产物与可应用产物区分

## 文档一致
- [ ] PR 正文/更新日志与实现一致，未接入不写已生效
- [ ] SPEC-CHANGELOG 同 PR 登记；计数/版本号四处一致
- [ ] 新脚本接 CI 自测，不只 py_compile

## CI 与终审并行（两段）
1. 逻辑先审：开 PR 即 register 并 bootstrap 独立 codex 会话（wenwen-pr-codex.py register 加 run --mode bootstrap 建会话，再 run --mode review 逻辑先审），不等 CI，P1 先修。
2. CI 全绿后增量确认：只核 CI 结果与增量 diff，绑最终 head 建议合并才合。
