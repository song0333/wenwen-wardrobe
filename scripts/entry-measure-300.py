#!/usr/bin/env python3
"""20 件样本录入测量计数（Issue #300，父 #296）。

口径真源 docs/ENTRY-MEASURE-300.md。输入是一次实测的记录 JSON：
逐件状态在待确认总览首屏时抄录（ready/缺必填/待核对必填/徽标/
是否高置信），确认段耗时与实测点击数从录屏数。脚本只做计数与
目标判定，不冒充真机结果：没给耗时/实测点击时对应目标报未测。

目标（用户裁决数值，Issue #296）：确认段 ≤120 秒、点击 ≤25 次、
高置信批量确认率 ≥90%、单件请核对徽标 ≤4。

用法：
  python3 scripts/entry-measure-300.py 记录.json [--json]
  python3 scripts/entry-measure-300.py --self-test

退出码：0 全部已测目标达标（未测不算达标也不算失败，单列）；
1 有已测目标不达标；2 输入不合法。
"""
import argparse
import json
import sys

FIELDS = {"category", "name", "season"}
# 缺必填补齐点击估算：品类开拉框加选定 2，名称点填框 1（打字不计
# 点击），季节点胶囊 1。待核对必填逐项点核对无误各 1。
MISSING_FIX_CLICKS = {"category": 2, "name": 1, "season": 1}
TARGET_SECONDS = 120
TARGET_CLICKS = 25
TARGET_HIGH_BATCH_RATE = 0.90
TARGET_BADGE_MAX = 4


class InvalidInput(Exception):
    pass


def validate(record, expect_items=20):
    if not isinstance(record, dict):
        raise InvalidInput("记录必须是 JSON 对象")
    items = record.get("items")
    if not isinstance(items, list) or len(items) != expect_items:
        raise InvalidInput(f"items 必须恰好 {expect_items} 件")
    seen = set()
    for item in items:
        if not isinstance(item, dict):
            raise InvalidInput("每件必须是对象")
        item_id = item.get("id")
        if not isinstance(item_id, str) or not item_id or item_id in seen:
            raise InvalidInput(f"件 id 缺失或重复：{item_id!r}")
        seen.add(item_id)
        for key in ("missing", "unverified"):
            value = item.get(key)
            if not isinstance(value, list) or not set(value) <= FIELDS:
                raise InvalidInput(f"{item_id} 的 {key} 只能含 category/name/season")
            if len(value) != len(set(value)):
                raise InvalidInput(f"{item_id} 的 {key} 有重复")
        if set(item["missing"]) & set(item["unverified"]):
            raise InvalidInput(f"{item_id} 同一字段不能既缺失又待核对")
        badge = item.get("badge")
        if not isinstance(badge, int) or isinstance(badge, bool) or badge < 0:
            raise InvalidInput(f"{item_id} 的 badge 必须是非负整数")
        # 徽标至少含待核对必填逐项（子品类与预填层只会再加），
        # 小于待核对数说明抄录漏数，不静默通过。
        if badge < len(item["unverified"]):
            raise InvalidInput(
                f"{item_id} 的 badge 小于待核对必填数，抄录漏数"
            )
        if not isinstance(item.get("highConfidence"), bool):
            raise InvalidInput(f"{item_id} 的 highConfidence 必须是布尔")
        # ready 与代码 ready gate 同口径：必填齐且待核对必填为空。
        expected_ready = not item["missing"] and not item["unverified"]
        if item.get("ready") is not expected_ready:
            raise InvalidInput(
                f"{item_id} 的 ready 与缺必填/待核对不一致，"
                f"应为 {expected_ready}"
            )
    elapsed = record.get("confirmElapsedSeconds")
    if elapsed is not None and (
        not isinstance(elapsed, (int, float))
        or isinstance(elapsed, bool)
        or elapsed < 0
    ):
        raise InvalidInput("confirmElapsedSeconds 必须是非负数或省略（未测）")
    clicks = record.get("observedClicks")
    if clicks is not None and (
        not isinstance(clicks, int) or isinstance(clicks, bool) or clicks < 0
    ):
        raise InvalidInput("observedClicks 必须是整数或省略（未测）")
    return items


def estimate_clicks(items):
    """点击估算模型（下限估算，实测以录屏计数为准）。

    起点是待确认总览首屏已打开：批量确认 1 次收全部 ready 件；
    剩余件点开第一件 1 次，之后逐件确认自动进下一件，不再回总览。
    每件剩余 = 补齐/核对点击 + 确认 1 次。预填层请核对可跳过，
    不计点击；打字、滚动、等待不计点击，单独记进耗时。
    """
    ready = [i for i in items if i["ready"]]
    rest = [i for i in items if not i["ready"]]
    clicks = 0
    if ready:
        clicks += 1
    if rest:
        clicks += 1
    for item in rest:
        clicks += sum(MISSING_FIX_CLICKS[f] for f in item["missing"])
        clicks += len(item["unverified"])
        clicks += 1
    return clicks


def measure(record, expect_items=20):
    items = validate(record, expect_items)
    ready = [i for i in items if i["ready"]]
    skipped = [i for i in items if not i["ready"]]
    skip_missing = [i for i in skipped if i["missing"]]
    skip_unverified_only = [i for i in skipped if not i["missing"]]
    overlap = [i for i in skipped if i["missing"] and i["unverified"]]
    high = [i for i in items if i["highConfidence"]]
    high_ready = [i for i in high if i["ready"]]
    badge_max = max(i["badge"] for i in items)
    badge_over = [i["id"] for i in items if i["badge"] > TARGET_BADGE_MAX]
    estimated = estimate_clicks(items)
    elapsed = record.get("confirmElapsedSeconds")
    observed = record.get("observedClicks")
    high_rate = (len(high_ready) / len(high)) if high else None

    def verdict(value, ok):
        if value is None:
            return "未测"
        return "达标" if ok else "不达标"

    targets = {
        "confirmSeconds": {
            "value": elapsed,
            "target": f"≤{TARGET_SECONDS}",
            "verdict": verdict(elapsed, elapsed is not None and elapsed <= TARGET_SECONDS),
        },
        "clicks": {
            "value": observed,
            "estimated": estimated,
            "target": f"≤{TARGET_CLICKS}",
            "verdict": verdict(observed, observed is not None and observed <= TARGET_CLICKS),
        },
        "highConfidenceBatchRate": {
            "value": high_rate,
            "target": f"≥{TARGET_HIGH_BATCH_RATE:.0%}",
            "verdict": verdict(
                high_rate,
                high_rate is not None and high_rate >= TARGET_HIGH_BATCH_RATE,
            ),
        },
        "badgeMax": {
            "value": badge_max,
            "overLimitIds": badge_over,
            "target": f"≤{TARGET_BADGE_MAX}",
            "verdict": verdict(badge_max, badge_max <= TARGET_BADGE_MAX),
        },
    }
    return {
        "sampleId": record.get("sampleId"),
        "total": len(items),
        "ready": len(ready),
        "skipped": len(skipped),
        "skipMissing": len(skip_missing),
        "skipUnverifiedOnly": len(skip_unverified_only),
        "skipOverlapMissingAndUnverified": len(overlap),
        "overallBatchRate": len(ready) / len(items),
        "highConfidenceTotal": len(high),
        "highConfidenceReady": len(high_ready),
        "badgeMax": badge_max,
        "estimatedClicks": estimated,
        "targets": targets,
        "allMeasuredPass": all(
            t["verdict"] != "不达标" for t in targets.values()
        ),
        "unmeasured": [
            name for name, t in targets.items() if t["verdict"] == "未测"
        ],
    }


def fixture_record():
    """合成 20 件夹具，只验计数算术，不代表真机达成（同单测夹具）。"""
    items = []
    for n in range(1, 15):
        items.append({
            "id": f"high-{n:02d}", "highConfidence": True, "ready": True,
            "missing": [], "unverified": [], "badge": 1 if n <= 2 else 0,
        })
    items += [
        {"id": "mid-season", "highConfidence": False, "ready": False,
         "missing": [], "unverified": ["season"], "badge": 1},
        {"id": "mid-category-name", "highConfidence": False, "ready": False,
         "missing": [], "unverified": ["category", "name"], "badge": 2},
        {"id": "mid-season-prefill", "highConfidence": False, "ready": False,
         "missing": [], "unverified": ["season"], "badge": 2},
        {"id": "missing-season-a", "highConfidence": False, "ready": False,
         "missing": ["season"], "unverified": [], "badge": 0},
        {"id": "missing-season-b", "highConfidence": False, "ready": False,
         "missing": ["season"], "unverified": ["name"], "badge": 1},
        {"id": "missing-category-season", "highConfidence": False,
         "ready": False, "missing": ["category", "season"],
         "unverified": [], "badge": 0},
    ]
    return {"sampleId": "synthetic-fixture-300", "items": items}


def self_test():
    result = measure(fixture_record())
    assert result["total"] == 20, result
    assert result["ready"] == 14, result
    assert result["skipped"] == 6, result
    assert result["skipMissing"] == 3, result
    assert result["skipUnverifiedOnly"] == 3, result
    assert result["skipOverlapMissingAndUnverified"] == 1, result
    assert result["highConfidenceTotal"] == 14, result
    assert result["highConfidenceReady"] == 14, result
    assert result["targets"]["highConfidenceBatchRate"]["value"] == 1.0
    assert result["badgeMax"] == 2, result
    # 批量1 + 点开1 + (1+1)+(2+1)+(1+1)+(1+1)+(1+1+1)+(2+1+1) = 18
    assert result["estimatedClicks"] == 18, result
    assert result["unmeasured"] == ["confirmSeconds", "clicks"], result
    assert result["allMeasuredPass"] is True, result

    failing = fixture_record()
    failing["confirmElapsedSeconds"] = 121
    failing["observedClicks"] = 26
    failing["items"][0]["badge"] = 5
    failed = measure(failing)
    assert failed["allMeasuredPass"] is False, failed
    assert failed["targets"]["badgeMax"]["overLimitIds"] == ["high-01"]

    badge_short = fixture_record()
    badge_short["items"][15]["badge"] = 0
    fractional = fixture_record()
    fractional["observedClicks"] = 0.5
    for bad in (
        {"items": fixture_record()["items"][:19]},
        {"items": [dict(i, ready=True) for i in fixture_record()["items"]]},
        badge_short,
        fractional,
    ):
        try:
            measure(bad)
        except InvalidInput:
            pass
        else:
            raise AssertionError("非法输入未被拒绝")
    boundary = fixture_record()
    boundary["confirmElapsedSeconds"] = 120
    boundary["observedClicks"] = 25
    at_target = measure(boundary)
    assert at_target["allMeasuredPass"] is True, at_target
    assert at_target["unmeasured"] == [], at_target

    no_high = fixture_record()
    for item in no_high["items"]:
        item["highConfidence"] = False
    no_high_result = measure(no_high)
    assert (
        no_high_result["targets"]["highConfidenceBatchRate"]["verdict"]
        == "未测"
    ), no_high_result
    print("entry-measure-300 self-test ok")


def main(argv=None):
    parser = argparse.ArgumentParser(description="20 件样本录入测量计数")
    parser.add_argument("record", nargs="?", help="实测记录 JSON 路径")
    parser.add_argument("--json", action="store_true", help="只输出 JSON")
    parser.add_argument("--self-test", action="store_true", help="跑合成夹具自测")
    args = parser.parse_args(argv)
    if args.self_test:
        self_test()
        return 0
    if not args.record:
        parser.error("需要记录 JSON 路径，或用 --self-test")
    try:
        with open(args.record, encoding="utf-8") as fh:
            record = json.load(fh)
        result = measure(record)
    except (OSError, json.JSONDecodeError, InvalidInput) as exc:
        print(f"输入不合法：{exc}", file=sys.stderr)
        return 2
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        print(f"样本 {result['sampleId']}：共 {result['total']} 件，"
              f"批量确认 {result['ready']} 件，跳过 {result['skipped']} 件"
              f"（缺必填 {result['skipMissing']}、待核对 {result['skipUnverifiedOnly']}、"
              f"两者都有 {result['skipOverlapMissingAndUnverified']}）")
        print(f"高置信 {result['highConfidenceReady']}/{result['highConfidenceTotal']} "
              f"进批量；徽标上限实测 {result['badgeMax']}；"
              f"点击估算 {result['estimatedClicks']} 次")
        for name, target in result["targets"].items():
            print(f"- {name}: {target['value']}（目标 {target['target']}）"
                  f"{target['verdict']}")
        if result["unmeasured"]:
            print(f"未测项：{', '.join(result['unmeasured'])}，不写达标")
    return 0 if result["allMeasuredPass"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
