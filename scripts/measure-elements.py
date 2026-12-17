#!/usr/bin/env python3
"""元素数值自动量测：设计值对实现值，输出 Markdown 数值表。

输入 JSON：元素数组，或 {"elements": [...]}。每个元素：
  {"name": "顶栏", "design": {"x": 0, "y": 0, "w": 361, "h": 56},
   "impl": {"x": 0, "y": 0, "w": 361, "h": 56}, "basis": "可选，保留差异依据"}
坐标以 361x800 视口左上角为原点，单位 dp。差值 = 实现 - 设计。
任一元素任一差值绝对值超过容差（默认 1dp）标超差，退出码 1；全过退出码 0；
输入不合法退出码 2。规范见 docs/ENGINEERING-SPECS.md 固定视口节。
"""
import argparse
import json
import sys

FIELDS = ("x", "y", "w", "h")


def fmt(v):
    r = round(float(v), 2)
    if r == int(r):
        return str(int(r))
    return f"{r:.2f}".rstrip("0").rstrip(".")


def signed(v):
    r = round(float(v), 2)
    return ("+" if r > 0 else "") + fmt(r)


def box(d):
    return ",".join(fmt(d[k]) for k in FIELDS)


def load(path):
    raw = sys.stdin.read() if path == "-" else open(path, encoding="utf-8").read()
    data = json.loads(raw)
    elements = data["elements"] if isinstance(data, dict) else data
    if not isinstance(elements, list) or not elements:
        raise ValueError("元素清单为空或不是数组")
    for i, el in enumerate(elements):
        if not isinstance(el, dict) or not el.get("name"):
            raise ValueError(f"第 {i + 1} 个元素缺 name")
        for side in ("design", "impl"):
            v = el.get(side)
            if not isinstance(v, dict) or any(
                not isinstance(v.get(k), (int, float)) for k in FIELDS
            ):
                raise ValueError(f"元素 {el['name']} 的 {side} 必须是含 x/y/w/h 数值的对象")
    return elements


def main():
    ap = argparse.ArgumentParser(
        description="元素数值自动量测：输入元素清单 JSON，输出 Markdown 数值表；"
        "任一差值绝对值超过容差标超差并退出 1，全过退出 0。",
        epilog="示例：python3 scripts/measure-elements.py scripts/measure-elements.example.json",
    )
    ap.add_argument("input", help="元素清单 JSON 路径，- 表示从标准输入读")
    ap.add_argument("--tolerance", type=float, default=1.0,
                    help="容差 dp，默认 1（规范定版值，改大须经用户确认）")
    args = ap.parse_args()
    try:
        elements = load(args.input)
    except (OSError, ValueError, KeyError) as e:
        print(f"输入不合法：{e}", file=sys.stderr)
        return 2

    print("| 元素 | 设计 x,y,w,h | 实现 x,y,w,h | 差值 x | 差值 y | 差值 w | 差值 h | 结论 |")
    print("| --- | --- | --- | --- | --- | --- | --- | --- |")
    failed = 0
    for el in elements:
        diffs = [el["impl"][k] - el["design"][k] for k in FIELDS]
        over = any(abs(d) > args.tolerance for d in diffs)
        failed += over
        verdict = "超差" if over else "通过"
        if el.get("basis"):
            verdict += f"（保留差异依据：{el['basis']}）"
        name = str(el["name"]).replace("|", "\\|")
        print(f"| {name} | {box(el['design'])} | {box(el['impl'])} | "
              + " | ".join(signed(d) for d in diffs) + f" | {verdict} |")
    print()
    print(f"共 {len(elements)} 个元素，超差 {failed} 个，容差 {fmt(args.tolerance)}dp："
          + ("不通过" if failed else "全部通过"))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
