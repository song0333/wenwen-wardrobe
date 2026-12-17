#!/usr/bin/env python3
"""元素数值自动量测：设计值对实现值，输出 Markdown 数值表。

坐标系（2026-12-17 定版）：设计图内屏 876px 宽，缩放至 361dp 宽时内屏高
812dp，元素设计坐标统一换算到 361x812 设计坐标系，换算式 dp = px * 361 / 876。
实现截图视口固定 361x800。两坐标系总高不同，禁止混比总高；元素差值以顶边
(0, 0) 对齐逐项量，偏移本身就是差异，不许平移设计层制造重合。
底栏单验：group 为 bottom_bar 的元素单列一节，不计入页面元素差和退出码，
按 D2 令牌单独验证，保留差异写 basis。

输入 JSON：元素数组，或 {"coordinate_system": {...}, "elements": [...]}。
每个元素：{"name": "顶栏", "design": {"x":0,"y":0,"w":361,"h":56},
"impl": {"x":0,"y":0,"w":361,"h":56}, "basis": "可选保留差异依据",
"group": "可选，bottom_bar 表示底栏单验"}。
design 是已换算到 361x812 的 dp 值；也可给 design_px（设计图内屏 px 值），
脚本按 dp = px * 361 / 876 自动换算。impl 是 361x800 视口内 dp 值。
coordinate_system 可覆盖 design/impl/source_px_width，缺省即定版值。
差值 = 实现 - 设计。元素可写 check_fields 只判定列出的字段，其余字段
只展示作参考（例如字形宽高与字号不是同一个量，位置 x/y 仍判定）。
任一页面元素任一判定差值绝对值超过容差（默认 1dp）标超差，
退出码 1；全过退出码 0；输入不合法退出码 2。
规范见 docs/ENGINEERING-SPECS.md 固定视口节。
"""
import argparse
import json
import sys

FIELDS = ("x", "y", "w", "h")
DEFAULT_COORD = {"design": "361x812", "impl": "361x800", "source_px_width": 876}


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
    coord = dict(DEFAULT_COORD)
    if isinstance(data, dict):
        coord.update(data.get("coordinate_system") or {})
        elements = data["elements"]
    else:
        elements = data
    if not isinstance(elements, list) or not elements:
        raise ValueError("元素清单为空或不是数组")
    scale = 361 / float(coord["source_px_width"])
    for i, el in enumerate(elements):
        if not isinstance(el, dict) or not el.get("name"):
            raise ValueError(f"第 {i + 1} 个元素缺 name")
        if "design" not in el and "design_px" in el:
            px = el["design_px"]
            if not isinstance(px, dict) or any(
                not isinstance(px.get(k), (int, float)) for k in FIELDS
            ):
                raise ValueError(f"元素 {el['name']} 的 design_px 必须是含 x/y/w/h 数值的对象")
            el["design"] = {k: px[k] * scale for k in FIELDS}
        for side in ("design", "impl"):
            v = el.get(side)
            if not isinstance(v, dict) or any(
                not isinstance(v.get(k), (int, float)) for k in FIELDS
            ):
                raise ValueError(f"元素 {el['name']} 的 {side} 必须是含 x/y/w/h 数值的对象")
        check = el.get("check_fields", list(FIELDS))
        if not isinstance(check, list) or not check or any(k not in FIELDS for k in check):
            raise ValueError(f"元素 {el['name']} 的 check_fields 必须是 x/y/w/h 的非空子集")
    return coord, elements


def print_table(elements, tolerance, bottom_bar=False):
    print("| 元素 | 设计 x,y,w,h | 实现 x,y,w,h | 差值 x | 差值 y | 差值 w | 差值 h | 结论 |")
    print("| --- | --- | --- | --- | --- | --- | --- | --- |")
    failed = 0
    for el in elements:
        diffs = [el["impl"][k] - el["design"][k] for k in FIELDS]
        check = el.get("check_fields", list(FIELDS))
        over = any(abs(el["impl"][k] - el["design"][k]) > tolerance for k in check)
        if bottom_bar:
            verdict = "底栏单验，不计入页面差"
        else:
            failed += over
            verdict = "超差" if over else "通过"
        if el.get("basis"):
            verdict += f"（保留差异依据：{el['basis']}）"
        name = str(el["name"]).replace("|", "\\|")
        print(f"| {name} | {box(el['design'])} | {box(el['impl'])} | "
              + " | ".join(signed(d) for d in diffs) + f" | {verdict} |")
    return failed


def main():
    ap = argparse.ArgumentParser(
        description="元素数值自动量测：输入元素清单 JSON，输出 Markdown 数值表；"
        "设计坐标 361x812（内屏 876px 宽换算 dp=px*361/876），实现视口 361x800，"
        "禁止混比总高；任一页面元素差值绝对值超过容差标超差并退出 1，全过退出 0；"
        "group=bottom_bar 的底栏元素单列验证，不计入页面差。",
        epilog="示例：python3 scripts/measure-elements.py scripts/measure-elements.example.json",
    )
    ap.add_argument("input", help="元素清单 JSON 路径，- 表示从标准输入读")
    ap.add_argument("--tolerance", type=float, default=1.0,
                    help="容差 dp，默认 1（规范定版值，改大须经用户确认）")
    args = ap.parse_args()
    try:
        coord, elements = load(args.input)
    except (OSError, ValueError, KeyError) as e:
        print(f"输入不合法：{e}", file=sys.stderr)
        return 2

    print(f"坐标系：设计 {coord['design']}（设计图内屏 {coord['source_px_width']}px 宽缩放至 "
          f"361dp，换算式 dp = px * 361 / {coord['source_px_width']}）；"
          f"实现 {coord['impl']} 视口。两坐标系总高不同，禁止混比总高，"
          "差值以顶边 (0,0) 对齐逐项量。")
    print()
    page = [e for e in elements if e.get("group") != "bottom_bar"]
    bar = [e for e in elements if e.get("group") == "bottom_bar"]
    failed = print_table(page, args.tolerance) if page else 0
    if bar:
        print()
        print("底栏单验（D2 毛玻璃悬浮对设计图平底栏，不计入页面元素差）：")
        print()
        print_table(bar, args.tolerance, bottom_bar=True)
    print()
    print(f"页面元素 {len(page)} 个，超差 {failed} 个，容差 {fmt(args.tolerance)}dp："
          + ("不通过" if failed else "全部通过"))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
