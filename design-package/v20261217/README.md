# 文文衣橱定版设计包 v20261217

十五页亮暗共三十张设计图，加三十张对应标注图。本包是 361x800 视口的定版设计参考，入仓版本为 WebP，PNG 原图保留在仓外，不把大体积原图塞进仓库。

## 内容

| 目录 | 内容 | 尺寸 | 数量 |
| --- | --- | --- | --- |
| design/ | 设计图，01 今日到 15 喜欢，亮暗双份 | 722x1600 px，即 361x800dp 的 2 倍，无手机框、无状态栏 | 30 |
| annotated/ | 标注图，左设计图右逐项标注，亮暗双份 | 1860x1600 px | 30 |
| manifest.json | 版本、尺寸、每张文件的字节数和 sha256、来源文件和转换方式 | - | 1 |

设计图由仓外 PNG 原图转 WebP，quality 90、method 6、不缩放。标注图直接采用仓外已生成的 WebP，未再压缩。每张图的来源路径、原图 sha256 和入仓文件 sha256 都在 manifest.json 里，核对时以 manifest 为准。

## 冲突时听谁的

优先级从高到低：

1. docs/SPEC-CHANGELOG.md 最新条目。
2. docs/DESIGN-ADJUDICATIONS.md 系统性差异裁决。
3. 设计令牌 docs/DESIGN-TOKENS.md、docs/DesignTokens.kt 和 app 内 DesignTokens.kt，以及元素契约 docs/ELEMENT-CONTRACT-361x800.md。
4. 本包设计图和标注图。
5. 旧图 design-sheets/ 三十张和 visual-baseline/v0.1.0/，只作历史参考，不再作定版依据。

## 底栏口径：药丸优先于旧图底栏

本包图和旧图里画的底栏不是现行口径。现行口径是 D2 毛玻璃悬浮胶囊加滑动药丸选中托底：

- 药丸 76x52dp、圆角 26dp、滑动 160ms；亮色驼棕 12%、按下 18%，暗色蜜桃 20%、按下 26%；按下缩放 0.95、选中放大 1.04，无 ripple，切换轻震动。
- 栏高 64dp、底距 12dp、总占用 76dp、左右内缩 16dp、圆角 28dp、图标本体 22dp、内容底部留白 92dp。
- 数值真源是令牌 BottomBar 和 bottomBarPill、bottomBarPillPressed；三态图见 design-sheets/bottom-bar-pill-states.png。
- 标注图页脚和逐项说明里写的「蜜桃粉短线 18x3dp、选中无托底」是药丸定版前的旧口径，不作依据。设计图里底栏的平底形态、选中样式同样不作依据，底栏只按令牌单验，不计入页面元素差。
- 药丸是否取代现有蜜桃粉短线，见 docs/DESIGN-ADJUDICATIONS.md 的 D5。D5 未经用户确认前，现有实现保留短线，不宣称已移除；确认后另开 PR 改代码、令牌、契约和基准。

只有 01 今日、02 衣橱、03 搭配带底栏，其余十二页无底栏。

## 令牌引用

- 颜色、字号五档 28/17/15/13/11sp、间距、圆角、底栏和药丸数值：docs/DESIGN-TOKENS.md。
- 令牌代码真源：app/src/main/java/com/wenwen/wardrobe/ui/theme/DesignTokens.kt，docs/DesignTokens.kt 为同步副本。改令牌算大改版，单独 PR 并登记 docs/SPEC-CHANGELOG.md。
- 元素坐标、容差和底栏单验：docs/ELEMENT-CONTRACT-361x800.md。
- 系统性差异怎么判：docs/DESIGN-ADJUDICATIONS.md。
- 开发和验收流程：docs/DEV-ACCEPTANCE-PROCESS.md。

## 使用约定

- 量测坐标系是 361x800dp。设计图 722x1600px 量得的像素值除以 2 换 dp。
- 标注图标记位置是示意定位，元素坐标以契约表量测为准，不以标记位置判差。
- 本包入仓不等于十五页验收通过。逐页超差、待量测和保留差异仍按契约表和裁决登记如实标注，不写成通过。
- 后续设计变更先更新设计包版本目录和 manifest，再开发；不直接覆盖本版文件冒充同一版本。
