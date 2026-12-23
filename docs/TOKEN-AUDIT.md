# 硬编码令牌审计与例外登记（第三波 E6，Issue #491）

扫描入口：`python3 scripts/token-audit.py`（自测 `scripts/test-token-audit.py`）。
口径：`ui/theme` 外全部 Kotlin 文件的 dp/sp/alpha 裸值。第三波 E1–E5
收敛后复跑（2026-12-23，基线 ff0d7d9）：违规 0，例外如下逐项登记。

## 例外（不收，数值原样保留）

- 1.dp 发丝线 58 处：描边、分隔线、虚线宽。发丝线是描边语义本身，
  入令牌只会多一层别名，各组 PR 已逐处登记。
- 0.dp 10 处：零间距/零偏移。
- TodayArtwork 图示绘制 alpha 8 处（0.38/0.88/0.92/0.78/0.7/0.45）：
  演示图示内部明暗，属图示绘制不进令牌层（E5 已登记口径）。
- graphicsLayer alpha 公式 4 处（如 `1f - collapseProgress`）：
  随手势进度计算，不是固定透明度档位。
- weight 比例、Preview 361x800：布局比例与预览视口，不属裸值口径。

## 行为常量口径定版

- delay 业务时序 9 处裸值保留：撤销窗口 5000（详情/导航三处）、
  编辑保存 6000、确认停留 1000、导航转场等待 350、提示停留 2500、
  今日刷新节流 100。均为业务时序不是动效时长，动效时长走
  WenwenTokens.Motion；改时序属行为变更，不混进零差异收敛。
- aspectRatio 4 处保留：洗牌卡 0.675、试穿格 0.72、衣橱网格 0.81
  两处。图片比例是内容几何契约，逐页登记在此，不设通用比例档。
- heightIn 上限已全部令牌化：筛选抽屉 520（Wardrobe.filterDrawerMaxHeight）、
  升级详情 320（Update.notesMaxHeight）为 E6 本片收敛，其余 heightIn
  此前已引用令牌。

## 防回潮

新代码裸 dp/sp/alpha（例外口径外）由 token-audit.py 判失败；
离群改值（5/7/9/13dp 等同值入令牌者）不在本片改值，留改值清单
单独 PR 附设计依据与亮暗截图。
