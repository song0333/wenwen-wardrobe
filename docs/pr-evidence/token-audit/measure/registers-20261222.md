# 测量登记册（Issue #425 第二步，Refs #328 #329）

基线 main `13a5234a`，scan330.py 复跑见 scan-step2-20261222.txt。本册只登记不整改，逐处给文件行号可复现。

## 触摸尺寸小于 44dp 候选（M-18 补扫，24 处静态候选）

口径：显式 height/size/heightIn 在 30-43dp 的修饰链静态候选，不含 Spacer。图标本体小不等于热区小，父级 padding/minTouchTarget（现行引用 59 处）可能已扩热区；逐处热区实测未做，判定一律未判定，第三步走查时逐处量热区，确认小于 44 的放大热区不改视觉尺寸。

| 文件:行号 | 静态值行 | 判定 |
|---|---|---|
| AddEntryDrawer.kt:187 | `.size(36.dp)` | 未判定（热区未量测） |
| ItemDetailScreen.kt:277 | `modifier = Modifier.size(40.dp),` | 未判定（热区未量测） |
| ItemDetailScreen.kt:313 | `Modifier.size(36.dp).clip(WenwenTokens.Radius.capsule)` | 未判定（热区未量测） |
| ItemDetailScreen.kt:995 | `modifier = Modifier.size(40.dp),` | 未判定（热区未量测） |
| ItemDetailScreen.kt:1022 | `Modifier.size(36.dp).clip(WenwenTokens.Radius.capsule)` | 未判定（热区未量测） |
| CaptureFlowScreen.kt:668 | `modifier = Modifier.size(40.dp),` | 未判定（热区未量测） |
| CaptureFlowScreen.kt:728 | `Modifier.size(40.dp).clip(CircleShape).background(colors.accentPink),` | 未判定（热区未量测） |
| FlowImportCommon.kt:124 | `modifier = Modifier.height(32.dp)` | 未判定（热区未量测） |
| FlowSelectorCommon.kt:120 | `modifier = Modifier.height(32.dp)` | 未判定（热区未量测） |
| LockDrawerScreen.kt:603 | `Modifier.size(40.dp)` | 未判定（热区未量测） |
| LockDrawerScreen.kt:666 | `Modifier.height(32.dp)` | 未判定（热区未量测） |
| ImportScreen.kt:412 | `Modifier.size(40.dp).clip(WenwenTokens.Radius.capsule)` | 未判定（热区未量测） |
| ImportScreen.kt:557 | `modifier = Modifier.size(30.dp),` | 未判定（热区未量测） |
| ImportScreen.kt:704 | `Modifier.size(40.dp).clip(WenwenTokens.Radius.capsule)` | 未判定（热区未量测） |
| MatchScreen.kt:500 | `.height(36.dp)` | 未判定（热区未量测） |
| MatchScreen.kt:747 | `.height(36.dp)` | 未判定（热区未量测） |
| MatchScreen.kt:1067 | `.size(34.dp)` | 未判定（热区未量测） |
| SettingsDetailCommon.kt:322 | `Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp))` | 未判定（热区未量测） |
| TryOnScreen.kt:1197 | `.height(32.dp)` | 未判定（热区未量测） |
| TryOnScreen.kt:1712 | `modifier = Modifier.size(32.dp),` | 未判定（热区未量测） |
| WardrobeLongPressPreview.kt:273 | `modifier = Modifier.size(40.dp),` | 未判定（热区未量测） |
| WardrobeLongPressPreview.kt:351 | `.heightIn(min = 32.dp)` | 未判定（热区未量测） |
| WardrobeScreen.kt:1489 | `.height(30.dp)` | 未判定（热区未量测） |
| WardrobeScreen.kt:1589 | `modifier = Modifier.size(40.dp),` | 未判定（热区未量测） |

## alpha 逐处复核（M-09/M-10，copy alpha 40 处加条件式 4 处）

分组口径沿 mapping M-09/M-10：禁用态与浮层、芯片底、徽标等 UI 语义候选令牌化，插画与照片渐变豁免登记。逐处分类待第三步片外专项（alpha 不在 #425 三步范围），本步只复核计数与清单完整性，对比度未量测。

| 文件:行号 | 行内容 |
|---|---|
| AddEntryDrawer.kt:189 | `.background(colors.accentPink.copy(alpha = 0.45f)),` |
| SharedComponents.kt:80 | `disabledContainerColor = colors.primaryButton.copy(alpha = 0.4f),` |
| SharedComponents.kt:231 | `.background(colors.accentPink.copy(alpha = 0.35f))` |
| ItemDetailScreen.kt:314 | `.background(colors.pageBackground.copy(alpha = 0.95f)),` |
| ItemDetailScreen.kt:1023 | `.background(colors.pageBackground.copy(alpha = 0.95f)),` |
| ItemDetailScreen.kt:1066 | `colors.onImageBadge.copy(alpha = 0.55f)` |
| EditItemScreen.kt:886 | `colors.onImageBadge.copy(alpha = 0.55f)` |
| MatchScreen.kt:750 | `WenwenTokens.lightColors.textPrimary.copy(alpha = 0.82f),` |
| MatchScreen.kt:914 | `color = color.copy(alpha = 0.55f),` |
| MuseImportComponents.kt:92 | `.background(colors.accentPink.copy(alpha = 0.35f))` |
| MyOutfitsScreen.kt:208 | `.background(colors.accentPink.copy(alpha = 0.35f))` |
| MyOutfitsScreen.kt:607 | `.background(colors.accentPink.copy(alpha = 0.35f))` |
| ShuffleScreen.kt:622 | `ambientColor = colors.accentCamel.copy(alpha = 0.28f),` |
| ShuffleScreen.kt:623 | `spotColor = colors.accentCamel.copy(alpha = 0.28f),` |
| ShuffleScreen.kt:636 | `colors.iconBackground.copy(alpha = 0.7f),` |
| ShuffleScreen.kt:723 | `.background(colors.surface.copy(alpha = 0.92f))` |
| ShuffleScreen.kt:763 | `.background(colors.surface.copy(alpha = 0.92f))` |
| ShuffleScreen.kt:924 | `WenwenTokens.lightColors.textPrimary.copy(alpha = 0.08f),` |
| ShuffleScreen.kt:928 | `drawGarment(item.kind, garmentColor(item.colorTier).copy(alpha = 0.88f))` |
| ShuffleScreen.kt:974 | `ambientColor = colors.accentCamel.copy(alpha = 0.22f),` |
| ShuffleScreen.kt:975 | `spotColor = colors.accentCamel.copy(alpha = 0.22f),` |
| ShuffleScreen.kt:1010 | `WenwenTokens.lightColors.textPrimary.copy(alpha = 0.08f),` |
| ShuffleScreen.kt:1016 | `garmentColor(item.colorTier).copy(alpha = 0.88f),` |
| StyleScreen.kt:246 | `2 -> photo.textSecondary.copy(alpha = 0.45f)` |
| TodayArtwork.kt:49 | `photo.accentPink.copy(alpha = 0.38f),` |
| TodayArtwork.kt:54 | `photo.accentPink.copy(alpha = 0.38f),` |
| TodayArtwork.kt:88 | `bottom.copy(alpha = 0.88f),` |
| TodayArtwork.kt:111 | `coat.copy(alpha = 0.92f),` |
| TodayArtwork.kt:121 | `coat.copy(alpha = 0.78f),` |
| TodayArtwork.kt:130 | `coat.copy(alpha = 0.7f),` |
| TodayArtwork.kt:151 | `coat.copy(alpha = 0.92f),` |
| TodayArtwork.kt:184 | `val outline = photo.textSecondary.copy(alpha = 0.45f)` |
| TodayScreen.kt:1029 | `.background(colors.iconBackground.copy(alpha = 0.55f)),` |
| TodayScreen.kt:1207 | `if (dark) colors.iconBackground.copy(alpha = 0.88f)` |
| TodayScreen.kt:1208 | `else colors.pageBackground.copy(alpha = 0.88f),` |
| TodayScreen.kt:1240 | `.background(colors.surface.copy(alpha = 0.94f))` |
| TryOnScreen.kt:1229 | `if (isDark) colors.primaryButton else colors.accentPink.copy(alpha = 0.55f),` |
| TryOnScreen.kt:1336 | `.background(photo.accentPink.copy(alpha = 0.40f))` |
| TryOnScreen.kt:1594 | `colors.accentCamel.copy(alpha = 0.45f)` |
| TryOnScreen.kt:1620 | `color = WenwenTokens.lightColors.onPrimaryButton.copy(alpha = 0.85f),` |
| MatchScreen.kt:1217 | `.background(colors.primaryButton.copy(alpha = if (completing) 0.4f else 1f))` |
| SettingsDetailCommon.kt:144 | `colors.primaryButton.copy(alpha = if (primaryButtonEnabled) 1f else 0.4f),` |
| TodayScreen.kt:661 | `.background(colors.surface.copy(alpha = if (swapEnabled) 1f else 0.45f))` |
| TodayScreen.kt:696 | `alpha = if (!controller.confirmed && !swapping) 1f else 0.45f,` |

## 颜色直引逐处复核（M-11/M-12，lightColors 15 行、darkColors 9 行）

分类：照片固定色与照片上固定文字图标豁免（照片不随暗色变暗）；主题判断比较豁免；CaptureFlowScreen 相机深色面 4 行待裁决（新设 cameraSurface 或登记豁免，M-12），不在 #425 三步范围。Color(0x) 裸值 0、Color.Transparent 0，纪律守住。

| 文件:行号 | 行内容 |
|---|---|
| MatchScreen.kt:750 | `WenwenTokens.lightColors.textPrimary.copy(alpha = 0.82f),` |
| MatchScreen.kt:759 | `tint = WenwenTokens.lightColors.onPrimaryButton,` |
| MatchScreen.kt:769 | `color = WenwenTokens.lightColors.onPrimaryButton,` |
| MatchScreen.kt:1085 | `WenwenTokens.lightColors.textPrimary` |
| ShuffleScreen.kt:924 | `WenwenTokens.lightColors.textPrimary.copy(alpha = 0.08f),` |
| ShuffleScreen.kt:1010 | `WenwenTokens.lightColors.textPrimary.copy(alpha = 0.08f),` |
| StyleScreen.kt:243 | `val photo = WenwenTokens.lightColors` |
| TodayArtwork.kt:14 | `val photo = WenwenTokens.lightColors` |
| TodayArtwork.kt:29 | `val photo = WenwenTokens.lightColors` |
| TodayArtwork.kt:181 | `val photo = WenwenTokens.lightColors` |
| TodayScreen.kt:1498 | `tint = WenwenTokens.lightColors.textPrimary,` |
| TryOnScreen.kt:1330 | `val photo = WenwenTokens.lightColors` |
| TryOnScreen.kt:1543 | `tint = WenwenTokens.lightColors.onPrimaryButton,` |
| TryOnScreen.kt:1612 | `color = WenwenTokens.lightColors.onPrimaryButton,` |
| TryOnScreen.kt:1620 | `color = WenwenTokens.lightColors.onPrimaryButton.copy(alpha = 0.85f),` |
| CaptureFlowScreen.kt:517 | `.background(WenwenTokens.darkColors.surface)` |
| CaptureFlowScreen.kt:539 | `color = WenwenTokens.darkColors.textSecondary,` |
| CaptureFlowScreen.kt:571 | `color = WenwenTokens.darkColors.textSecondary,` |
| CaptureFlowScreen.kt:586 | `color = WenwenTokens.darkColors.textPrimary,` |
| MatchScreen.kt:85 | `if (LocalWenwenColors.current.surface == WenwenTokens.darkColors.surface) {` |
| ShuffleScreen.kt:628 | `if (colors == WenwenTokens.darkColors) {` |
| StyleScreen.kt:293 | `val dark = colors == WenwenTokens.darkColors` |
| TodayScreen.kt:977 | `val dark = colors.pageBackground == WenwenTokens.darkColors.pageBackground` |
| TryOnScreen.kt:1189 | `val isDark = colors == WenwenTokens.darkColors` |

## 同义多名与暗色缺配（M-19 补扫）

- 圆角 12dp 只有 searchField 一名却被照片格等非搜索语义需要（M-05），是同值异义，第三步片 0 正名小面档，见 mapping-14 命名登记。
- 间距 16dp 无 Spacing 档名，Header.sideMargin=16 是页眉边距语义不可借用，第三步片 0 新增内容间隔档。
- 字号 14sp bodySmall 与 Material bodySmall 槽位（现映射 caption 13sp）同名异值，第三步删 bodySmall 后同名问题消失，删档前不改 Theme 映射（#426 口径）。
- 颜色令牌亮暗双值在 DESIGN-TOKENS.md 已登记，本轮未发现暗色缺配新证据；暗色渲染对比未量测，不写通过。
- 与 #289 M3 映射对齐不另起一套，本步未发现新的同义多名证据之外的旧名废弃项。

## 14sp 字重差异逐处登记（M-13）

| 文件:行号 | 基底 | 字重 | 目标 |
|---|---|---|---|
| FinalizeScreen.kt:369 | body copy 14 | SemiBold | body 15 SemiBold |
| FinalizeScreen.kt:419 | body copy 14 | SemiBold | body 15 SemiBold |
| MatchScreen.kt:241 | caption copy 14 | Normal（继承） | caption 13 Normal |
| MatchScreen.kt:516 | body copy 14 | SemiBold | body 15 SemiBold |
| MatchScreen.kt:591 | caption copy 14 | Normal（继承） | caption 13 Normal |
| MatchScreen.kt:688 | body copy 14 | SemiBold | body 15 SemiBold |
| MatchScreen.kt:783 | body copy 14 | SemiBold | body 15 SemiBold |
| MatchScreen.kt:1036 | body copy 14 | SemiBold | body 15 SemiBold |
| TryOnConfigImportUi.kt:299 | body copy 14 | SemiBold | body 15 SemiBold |

bodySmall 令牌是 Normal 无衬线，与 7 处 SemiBold 不一致，第三步逐处 copy 字重，不直接套令牌丢字重。衬线差异：9 处均无衬线（body/caption 基底），无衬线标题混入。

## 未验证项

触摸热区、alpha 对比度、暗色对比与紫灰泄漏均未量测；本册候选清单不支撑整改结论，第三步及 alpha/颜色专项逐处量测后才定。

