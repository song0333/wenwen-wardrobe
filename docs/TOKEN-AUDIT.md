# 硬编码令牌审计与例外登记（第三波 E6，Issue #491）

扫描入口：`python3 scripts/token-audit.py`（自测 `scripts/test-token-audit.py`）。
口径：`ui/theme` 外全部 Kotlin 文件的 dp/sp/alpha 裸值。第三波 E1–E5
收敛后复跑（2026-12-23，基线 ff0d7d9）：违规 0，例外如下逐项登记。
2026-12-25 基线 af7aba05 复跑（Issue #576）：违规 0，例外计数更新为发丝 48、
零值 9、图示 alpha 8、alpha 公式 4；例外编号 EXC-01 至 EXC-07 与扫描格式
见 docs/AGENT-RULES.md。
2026-12-25 #577 1b 接线：token-audit.py 新增 SCAN-COPY-01 括号配平跨行扫描，
固定 fontWeight copy 与 fontSize/fontFamily copy 判违规（须走复合档），
状态条件字重 9 处计 copy_conditional 白名单；Typography letterSpacing 判违规。

## 例外（不收，数值原样保留）

- 1.dp 发丝线 48 处（EXC-01）：描边、分隔线、虚线宽。发丝线是描边语义本身，
  入令牌只会多一层别名，各组 PR 已逐处登记。
- 0.dp 9 处（EXC-02）：零间距/零偏移。
- TodayArtwork 图示绘制 alpha 8 处（EXC-03）（0.38/0.88/0.92/0.78/0.7/0.45）：
  演示图示内部明暗，属图示绘制不进令牌层（E5 已登记口径）。
- graphicsLayer alpha 公式 4 处（EXC-04）（如 `1f - collapseProgress`）：
  随手势进度计算，不是固定透明度档位。
- weight 比例、Preview 361x800（EXC-05）：布局比例与预览视口，不属裸值口径。

## 行为常量口径定版

- delay 业务时序 10 处裸值保留（EXC-06，af7aba05 实测）：撤销窗口 5000 四处、
  编辑保存 6000、确认停留 1000、导航转场等待 350、提示停留 2500、
  帧等待 16 两处（搭配/洗牌）。均为业务时序不是动效时长，动效时长走
  WenwenTokens.Motion；改时序属行为变更，不混进零差异收敛。
- aspectRatio 6 处保留（EXC-07，af7aba05 实测）：裁剪框、心动封面两处、
  洗牌卡、衣橱瀑布流两处，均取令牌或函数定高。图片比例是内容几何契约，
  逐页登记在此，不设通用比例档。
- heightIn 上限已全部令牌化：筛选抽屉 520（Wardrobe.filterDrawerMaxHeight）、
  升级详情 320（Update.notesMaxHeight）为 E6 本片收敛，其余 heightIn
  此前已引用令牌。

## 防回潮

新代码裸 dp/sp/alpha（例外口径外）由 token-audit.py 判失败；
离群改值（5/7/9/13dp 等同值入令牌者）不在本片改值，留改值清单
单独 PR 附设计依据与亮暗截图。
