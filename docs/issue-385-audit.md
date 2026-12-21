# Issue #385 审计台账：列表稳定 key 与动效时长语义分类

基线 main `0008a56f`（test.33 之后）。方案经 codex（AxonHub）讨论裁决：
补齐身份与复用类型、完成语义裁决、冻结现有动效数值。不为凑五档把
160/80/180 改成 200；「清零」指未分类、未映射、未裁决的生产动效
时长清零，不是所有调用只许用五个数值。规范裁决登记在
docs/SPEC-CHANGELOG.md 2026-12-21 条目。

## 一、列表盘点（Lazy 发射点全覆盖）

口径：每个实际发射 Lazy 子项的路径都显式给稳定 key 与 contentType，
封装调用核对最终透传。门禁测试 `LazyListBaselineTest.
everyLazyEmissionDeclaresKeyAndContentType` 扫描 ui 源码，新增发射点
漏写任一项先红，同步更新本表后才许过。

| 位置 | key | contentType | 说明 |
| --- | --- | --- | --- |
| detail/ItemDetailScreen 照片行 | `photo:<photo.id>` | PHOTO_CELL | 原有 id key 补类型并加命名空间 |
| flowedit/EditItemScreen 照片行 | `photo:<photo.id>` | PHOTO_CELL | 同上 |
| flowedit/EditItemScreen 加照片格 | `add-photo` | `edit-item:add-photo-cell` | 与照片格不同构，单独类型 |
| flowselector/ItemSelectorScreen 单品格 | `item-selector:item:<id>` | ITEM_CARD | 前缀防与页脚静态 key 碰撞 |
| flowselector/ItemSelectorScreen 页脚整行 | `item-selector:footer` | `item-selector:footer-row` | 原无 key 无类型，本次补齐 |
| flowselector/LockDrawerScreen 单品行 | `<id>` | `lock-drawer:item-row` | 无静态兄弟项，保留业务 id |
| tagparams 选项行（含未设置） | `tag-params:option:<key>`、`tag-params:unset` | `tag-params:option-row` | 未设置原无 key，本次补齐 |
| tagparams 品类标题 | `cat-<category>` | HEADER | 标题行 |
| tagparams 品类整选与子品类行 | `cat-only-<category>`、`tag-params:sub:<name>` | `tag-params:option-row` | 子品类是枚举，name 全仓唯一且稳定；与选项行同构共用类型 |
| tryon/TryOnScreen 分解格（>5 件滚动网格） | `tryOnItemKeys` | ITEM_CARD | 见下身份修复 |
| wardrobe/WardrobeScreen 单品格 | `wardrobe:item:<id>` | ITEM_CARD | 前缀防与静态行 key 碰撞 |
| wardrobe 加载/空/错误/警告/已选胶囊/无结果整行 | `wardrobe:loading`、`wardrobe:empty`、`wardrobe:error`、`wardrobe:warning`、`wardrobe:selected-capsules`、`wardrobe:no-results` | 各自 `wardrobe:*-row` | 原六处无 key 无类型，互斥分支也分开身份，不继承彼此状态 |
| wardrobe 骨架格 x6 | `wardrobe:skeleton:<槽位>` | `wardrobe:skeleton-cell` | 固定六个无业务身份的占位槽位，下标即槽位身份；改成可排序业务项必须重审 |
| flowimport/PendingConfirmScreen 待确认行 | `pending:<id>` | PENDING_ROW | 经 WenwenLazyColumn 透传，已核实 |
| myoutfits/MyOutfitsScreen 搭配卡与标题 | `outfit:<segment>:<id>`、`header:my-outfits` | OUTFIT_CARD、HEADER | 经 WenwenLazyColumn 透传，已核实 |
| lazy/WenwenLazyList 封装 | 调用方 key 透传 | 调用方 contentType 透传 | 唯一封装点 |

TryOn 身份修复：原 key 为 `item.id.ifBlank { "cell-$index" }`，演示
单品 id 可为空（ShuffleModels 演示套），排序后下标不是稳定身份。
改为排序前用 `tryOnItemKeys(items)` 与单品绑定：有业务 id 用 id，
空 id 用内容身份（名称/细节/种类/品类/照片哈希），内容完全相同的
多件按原序出现次序区分。重排后同一件 key 不变，单测
`TryOnExploded368ControllerTest.stableKeysSurviveReorderAndBlankIds`
覆盖。`WenwenLazyContentType.SECTION` 当前零引用，保留待单独判断，
不在本项顺带清理类型体系。

行为风险说明：补 key/contentType 不改布局参数，但会改变组合复用与
状态归属，这正是修复目的（状态不串项）。截图基准不更新，CI
Screenshot tests 绿加受影响页同配置对比作零漂移证据；动态手感
（滚动位置、选中态恢复）真机未验，登记在 PR 与 Issue。

## 二、动效时长审计表

语义分类四类：快速反馈、空间转场、物理手势、环境循环。框架默认
动效与非动画等待单列，不伪造固定毫秒数。

| 调用位置 | 属性 | 语义分类 | 时长与曲线 | 来源 | 裁决 | 减少动效 |
| --- | --- | --- | --- | --- | --- | --- |
| WenwenBottomBar 药丸滑动 | 位移 | 空间转场 | 160ms，默认缓动 | Motion.bottomBarPillMs | 保留 test.33 基线；#389 经 WenwenMotion.bottomBarPillSpec 取用 | snap 直接落位 |
| WenwenBottomBar 加号按压缩放、Tab 按压/选中缩放 | 缩放 | 快速反馈 | 160ms，默认缓动 | Motion.bottomBarPressMs（与药丸分名） | 数值不变；#389 经 WenwenMotion.bottomBarPressSpec 取用 | snap |
| TodayScreen 收藏书签脉冲 | 缩放 1.25 后复原 | 快速反馈 | 两段各 80ms，名义总时长 160ms | Motion.bookmarkPulseLegMs | 保留，不改五档；#389 经 WenwenMotion.bookmarkPulseSpec 取用 | 不缩放 |
| TodayScreen 叠卡飞出/回弹/取消回弹（4 处） | 位移 | 物理手势（手势结束后的结算） | 180ms 固定 tween 默认曲线，非速度驱动 | Motion.cardSettleMs | 保留现状；#389 经 WenwenMotion.todayCardSettleSpec 取用 | 飞出直提交、回弹不动画 |
| WardrobeScreen 搜索胶囊收放 | 展开进度 | 空间转场 | 180ms，默认缓动 | Motion.searchCapsuleMs | 保留；#389 经 WenwenMotion.searchCapsuleSpec 取用 | snap |
| TodayScreen 滑动提示淡入 | 透明度 | 快速反馈 | 240ms | Motion.durationFeedback | 五档内；#389 试点经 WenwenMotion.noticeFadeSpec 取用，数值曲线不变 | 静态切换 |
| ShuffleScreen 飞出与回弹 | 位移 | 物理手势结算 | 180ms，easingStandard（#386 由 240 改与今日统一） | Motion.cardSettleMs | 组件特定时长已登记；#389 经 WenwenMotion.shuffleCardSettleSpec 取用，取消同 180ms 回弹 | 直提交 |
| WenwenApp 二级页进入淡入 | 透明度 | 空间转场 | 280ms，easingStandard | Motion.durationStandard | #389 已收敛双入口，spec 经 WenwenMotion.pageEnterSpec 取用 | 静态切换 |
| 换一套等待（Today/Match/TryOn 各 1 处 delay 320） | 无 | 非动画等待 | 320ms | Motion.durationSwap | 等待不是动画时长，不计入动效收敛 | 同 |
| Pager  animateScrollToPage（详情/编辑/长按预览） | 页滚动 | 空间转场 | 框架默认 spec | Compose Pager | 登记默认，不替换 | 跟随系统 |
| ModalBottomSheet/AlertDialog/DropdownMenu | 容器进出 | 空间转场 | Material 默认 | Material3 | 登记默认；升级后组件价值判定在 #391 | 跟随系统 |
| CircularProgressIndicator（多页） | 旋转 | 环境循环 | Material 默认 | Material3 | 登记默认，不用 durationProgress 强替换 | 跟随系统 |
| 启动动图 | GIF 资源 | 环境循环 | 资源自身 3 秒循环 | assets 动图 | 资源控制，无代码时长 | 静态帧口径见规范 |
| 提示停留与焦点等待 delay（5000/6000/2500/1000/350/100） | 无 | 非动画等待 | 各值 | 页面逻辑 | 不属于动效时长 | 同 |

五档令牌处置：未引用动效令牌共 8 个（durationFast 200、
durationStandard 280、durationProgress 480、cardStagger 40、
splashLoop 3000、sparkleLoop 2400、easingSine、springFeedback），
按令牌扫描基线裁决不直接删，保留并在令牌注释标注，升级后对接
MotionScheme（#389）时统一判定去留；不为制造引用强行改链路。
手势弹簧模型归 #386。本项不改任何生产动效数值、曲线、目标值与顺序。

#389 处置更新（2026-12-21）：durationFast、durationStandard、
durationProgress 保留映射 standard 档位，cardStagger 保留为语义
延迟，springFeedback 保留为 expressive 预设默认不用；splashLoop、
sparkleLoop、easingSine 已从运行时令牌删除并登记 SPEC-CHANGELOG。
逐页散写动画时长已清零：页面淡入、今日提示淡入、底栏
160x3、书签 80x2、今日与洗牌结算 180、搜索收放 180、锁定
抽屉移出 160 与回弹弹簧全部经 WenwenMotion 语义 spec 取用，
数值、曲线与减少动效行为不变，常量迁入 Motion 语义令牌。
非动画等待与框架默认动效登记保留。

## 三、验收对照

- key 全覆盖清单闭合：上表逐条有结果，门禁测试防漏网。
- 表外时长：160/80/180 全部完成语义裁决并命名登记，未映射项清零。
- 截图零非预期漂移：不刷新基准，CI Screenshot tests 与受影响页
  对比作证据；动态与真机项未验如实登记。
- #386 边界：本项不改速度判断、不改叠卡时长与模型。

## 四、令牌扫描基线引用（只读线，升级漂移判定同口径）

只读线令牌扫描结论纳入本审计基线，升级后漂移判定按同口径复跑对比；
整改切分归 #330 等升级后处理，不在两天内落码。详情见 #326 评论
7904038364、#327 评论 7904038868。

- 14dp 圆角 46 处无对应令牌。
- 14sp 字号 43 处裸用。
- 表外时长 180/80 共 7 处（本项已逐处语义裁决并命名登记，数值不变）。
- 未引用令牌 14 个，其中动效占 8 个：durationFast 200、
  durationStandard 280、durationProgress 480、cardStagger 40、
  splashLoop 3000、sparkleLoop 2400、easingSine、springFeedback；
  MotionScheme 对接裁决不直接删，升级后 #389 统一判定。
  #389 已处置：删 splashLoop、sparkleLoop、easingSine，其余保留
  映射或预设，见上文处置更新。
- 表外时长定位（基线 main 0008a56f）：tween 裸值 7 处，180ms 5 处
  在 TodayScreen:1024/1091/1098/1113 与 WardrobeScreen:239，
  80ms 2 处在 TodayScreen:896-897；本项已逐处命名登记。
- 药丸 160 是令牌语义裁决（保留基线、分名登记），不是表外裸值。
- 14dp 圆角与 14sp 字号转 #328/#122，不在两天内落码。
- 证据：~/workspace/proactivity/wenwen-readonly-20261221/scan-out.txt
  与 comment326/327.md；升级后复跑同脚本对比，只拦新增违规。
- 裸色值零处；颜色 31 字段亮暗成对。
