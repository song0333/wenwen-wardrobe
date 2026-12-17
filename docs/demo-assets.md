# 演示素材标注

演示素材只用来看界面样子，不是朋友的真实衣服，也不是真 AI 生成结果。
界面里带「演示」标签。真数据和真 AI 接入后，删掉演示素材和对应映射。

## 洗牌页（05）

位置：`app/src/main/res/drawable-nodpi/`，文件名带 `demo_` 前缀。
放资源目录是为了界面直接引用，截图测试固定使用同一份素材。

| 文件 | 内容 | 处理 |
|---|---|---|
| `demo_shuffle_hero.webp` | 奶油开衫、白衬衫、黑百褶长裙、乐福鞋、托特包真人演示图 | 裁去顶部空位，两侧补摄影底到卡片比例，压到 1080 宽 WebP |
| `demo_shuffle_item_cardigan.webp` | 奶油开衫商品图 | 五格图切分，裁切补底到单品格比例，360 宽 WebP |
| `demo_shuffle_item_shirt.webp` | 白衬衫商品图 | 同上 |
| `demo_shuffle_item_skirt.webp` | 百褶长裙商品图 | 同上 |
| `demo_shuffle_item_loafers.webp` | 乐福鞋商品图 | 同上 |
| `demo_shuffle_item_tote.webp` | 托特包商品图 | 同上 |

六张合计约 66KB，原图合计约 512KB。
只对应演示数据第一套。其余五套暂无素材，保留图示占位，不拿第一套照片冒充。
同名单品在后续演示套出现时复用同一张单品图。非演示模式不显示演示图。
照片和商品图在暗色模式下不变暗，和设计图一致。
