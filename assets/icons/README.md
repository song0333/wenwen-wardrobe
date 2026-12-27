# 文文衣橱图标集（共享基线定版）

定版日期：2026-12-17。来源：PR #18（衣橱页）和 PR #22（搭配页）各带一套图标，
两套有 7 个 drawable 文件不一致。本目录抽成共享基线先定版，页面 PR 变基到
main 后直接用这里的版本，不再各带一套。推翻单件形状时新增记录说明原因，
不静默改形。

## 口径

- SVG 源文件在本目录，共 47 个（含收藏实心态 bookmark-filled、喜欢实心态 like-filled）。
  预览页 preview.html 亮暗双份，改 SVG 时同步重生。
- Android vector drawable 在 app/src/main/res/drawable/ic_*.xml，共 38 个，
  是 #18 与 #22 两套的并集去重。24dp 网格，主线宽 1.8，圆角线端，
  单一蜜桃粉强调 #F6B8C6，图标本体颜色由调用处 tint。
- 还没有 drawable 的 9 个 SVG：backup、bell、copy、
  moon、restore、storage、tag、trash、update。页面要用时按本目录 SVG
  机械转换新增，不改形状；转换和页面同 PR 提交。camera、album 已于
  06 录入页 PR 按此口径机械转换新增，edit 已于 08 单品详情页 PR 机械转换新增。设计图 06 的连拍扫描框、拍今日
  穿搭人像相机、待确认剪贴板不在本集，缺素材待确认生成后补入，
  确认前暂用共享集语义图标 camera/dress/check 并在 PR 登记形状差。
- 图标只用本集，不各屏自创，不切生成图当图标。读屏文字写用途不写长相。

## 7 个不一致文件的定版

| 文件 | #18 | #22 | 定版 | 依据 |
| --- | --- | --- | --- | --- |
| ic_bookmark_filled | 实心加描边 | 实心无描边 | #22 | 实心加描边会比收藏线条版每边大 0.9dp，状态切换时轮廓跳动；无描边与线条版同轮廓 |
| ic_expand | 四角括号 | 对角箭头 | #18 | 主线今日页现用 Material Fullscreen 四角形，语义是全屏放大；对角箭头更像外链 |
| ic_filter | 两条滑杆 | 三条滑杆（同旧主线 SVG） | #18 | 衣橱基准图实测两条滑杆空心圆钮，见 #18 元素量测清单；基准图是视觉真源，旧 SVG 三条作废 |
| ic_like_filled | 实心加描边 | 实心无描边 | 不定版 | 实心爱心缺素材，登记 D3，见下 |
| ic_more | 圆点 y=10.6 | 圆点 y=12 | #22 | 24 网格中心是 12，圆点居中 |
| ic_share | 带蜜桃粉横线 | 无横线 | #18 | 主线 share.svg 本来带蜜桃粉横线，drawable 必须和 SVG 一致 |
| ic_unlock | 开锁加粉色锁芯杆 | 开锁无锁芯杆 | 不定版 | unlock 和 lock-open 同形，登记 D3，见下 |

另外两处一并统一：

- ic_ruler 只有 #18 有，收入共享集。ic_lock_open 当时只有 #22 有未收入，2026-12-17 晚 D3 补齐时收入，见文末补齐记录。
- plus 两套都是线宽 1.5，和定版线宽 1.8 不一致，drawable 注释还写着 1.8。
  统一改 1.8。#18 变基后衣橱页加号会略粗，截图基准在 #18 内刷新。
- settings 两套一致改齿轮形，收入共享集，旧主线放射形 SVG 作废。

## D3 补齐记录（2026-12-17 晚，PR #20）

原缺失登记为历史裁决；用户 2026-12-17 确认补齐方向后，本次新增共享资产，
不用近似 Material 图标、运行时镜像或 unlock 别名冒充。

- chevron-left：采用已登记候选 m15 5-7 7 7 7，24 网格、线宽 1.8、圆角线端；
  新增 SVG 与 ic_chevron_left，04 试穿返回与查看详情方向已接入。
- like-filled：复用 like.svg 外轮廓，实心无描边（与 bookmark-filled 同口径，
  状态切换轮廓不跳动）；新增 SVG 与 ic_like_filled，喜欢选中态粉色实心加读屏 selected。
- lock-open：新增独立 SVG 与 ic_lock_open，无 unlock 别名。锁身与 lock.svg 一致，
  锁梁右端止于 y=8，与锁身 y=10.4 留出开口，一眼分清未锁定；保留粉色锁孔及锁芯杆。
  05 洗牌锁定圆钮接入，未锁定用开锁、已锁定用闭合锁。
- preview.html 亮暗双份已同步重生为 41 个。
- chevron-left：#18 与 #22 候选相同（m15 5-7 7 7 7），仍待确认。
  确认前返回用 back，不把 chevron-right 镜像冒充定版。
- 实心爱心 like-filled：2026-12-17 线 A（01 今日）按 D3 补齐方向入共享集，
  形状沿用 like 线条版轮廓实心填充、无描边，选中态蜜桃粉填充加文字和读屏状态区分。
- lock-open：只有 #22 有候选；unlock 与它同形，换名不算补齐，
  两名都不进共享集。确认前未锁定不用闭合锁冒充开锁，
  靠文字标签、填充或底色和读屏状态区分。

## Muse 导入四图标补齐（2026-12-19，Issue #222）

- import、warning、batch、select-all 按共享集风格（24 网格、线宽 1.8、圆角线端、单一蜜桃粉强调）补齐 SVG 与 drawable，共享集增至 45 个 SVG。用户 2026-12-19 确认设计修正版后入仓，不顶替。

## 天气图标第三组（2026-12-21，Issue #401）

- 天气图标由 Marley 生成资产入仓，不用 SVG 顶替：云朵加右上太阳，
  太阳中心蜜桃粉实心点，与搜索、筛选、书签、洗牌同线宽圆头风格。
  源文件 weather-capsule.png（驼棕线，胶囊内亮暗两版同用）与
  weather-dark.png（奶油线，胶囊外暗色备用），均为 256px 透明底
  两色位图，粉点固定蜜桃粉不许整图 tint。Android drawable 在
  app/src/main/res/drawable-nodpi/ic_weather_capsule.png 与
  ic_weather_dark.png，与源文件逐字节一致。
- 今日页天气胶囊去文字只放 24dp 图标，胶囊底浅粉 #FCE4E9 亮暗
  同值（weatherCapsuleBackground 令牌），视觉高 40、热区高 48，
  TalkBack 播报「查看天气，打开本地天气应用」。定版图线色约
  #B4855A，对浅粉底对比度约 2.6:1 如实登记，图标为装饰图形，
  按钮语义由读屏文案承担。
- 总数口径：共享集 47 个 SVG 加 1 个天气图标的 2 份位图。
  AGENTS 与 DESIGN-TOKENS 旧计数（41/38）本 PR 同步修正。
  preview.html 亮暗面板已加天气位图预览。

## 试穿刷新图标（2026-12-22，Issue #420 片 2）

- update 按本目录 SVG 机械转换新增 ic_update，形状不改，用作试穿页状态行刷新图标，读屏文案写用途「刷新试穿队列」。

## 筛选漏斗图标（2026-12-27，Issue #626）

- filter-funnel 按共享集风格（24 网格、线宽 1.8、圆角线端与连接）新增 SVG 与 drawable ic_filter_funnel，共享集增至 46 个 SVG。衣橱筛选展开、收起与飞行副本三处统一 24dp 描边漏斗 tint textPrimary，与收起态搜索图标同尺寸同色同线宽，不带圆圈底；原生成图 ic_filter_funnel_light/dark 两份 PNG 退役删除。既有 filter.svg 两条滑杆保留在共享集，不再是衣橱筛选入口形状。用户 2026-12-27 确认效果图后入仓。

## 衣橱回顶图标（2026-12-27，Issue #627）

- wardrobe-top 按用户选定 B 半圆代钩版新增 SVG 与 drawable ic_wardrobe_top，共享集增至 47 个 SVG。基于 ic_wardrobe 原坐标去钩，半圆穹顶（圆心 12,7.4、半径 2.7）坐衣架顶点上方，衣架三角不变，24 网格线宽 1.8 圆角线端。衣橱页上滑显示底栏时当前 Tab 变此图标、可见标签保持「衣橱」（Issue #639，读屏报回到顶部），回顶恢复原图标；preview.html 亮暗同步。
