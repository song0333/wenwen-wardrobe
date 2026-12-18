package com.wenwen.wardrobe.ui.share

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import com.wenwen.wardrobe.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 分享卡保存到系统相册。
 *
 * 最低 Android 13，往相册 Pictures/文文衣橱 写自己生成的图片不需要存储权限，
 * 走 MediaStore 待定写入：先 IS_PENDING 占位，写完再放行，失败删掉占位，
 * 相册里不会留下半张坏图。
 */
object ShareImageSaver {

    const val ALBUM_RELATIVE_PATH = "Pictures/文文衣橱"

    fun fileName(nowMillis: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(nowMillis))
        return "wenwen-outfit-$stamp.jpg"
    }

    fun pendingValues(displayName: String): ContentValues = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_RELATIVE_PATH)
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }

    /** 成功返回相册 Uri，失败返回 null 并清掉占位。调用方放 IO 线程。 */
    fun saveToAlbum(context: Context, bitmap: Bitmap, nowMillis: Long = System.currentTimeMillis()): Uri? {
        val resolver = context.contentResolver
        val uri = resolver.insert(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            pendingValues(fileName(nowMillis)),
        ) ?: return null
        return try {
            val written = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            } ?: false
            if (!written) {
                resolver.delete(uri, null, null)
                return null
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            // 发布没生效图片在相册里不可见，不能报成功
            if (resolver.update(uri, done, null, null) != 1) {
                resolver.delete(uri, null, null)
                return null
            }
            uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    /**
     * 按分享页卡片版式渲染一张图：左上身图、右五件单品、下分隔线和文案。
     * 尺寸按卡片 dp 乘 3，颜色由页面当前亮暗令牌传入，存图和页面同亮暗。
     */
    fun renderCard(
        context: Context,
        surfaceArgb: Int,
        dividerArgb: Int,
        textPrimaryArgb: Int,
        textSecondaryArgb: Int,
        accentPinkArgb: Int,
        productBgArgb: Int,
    ): Bitmap {
        val s = 3f
        val width = (321 * s).toInt()
        val pad = 16 * s
        val heroH = 430 * s
        val height = (16 + 430 + 16 + 1 + 14 + 18 + 7 + 24 + 12 + 18 + 16).times(s).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
        val canvas = Canvas(bitmap)
        canvas.drawColor(surfaceArgb)

        val contentW = width - pad * 2
        val heroW = contentW * 1.6f / 2.6f
        drawCropped(context, canvas, R.drawable.demo_tryon_hero,
            RectF(pad, pad, pad + heroW, pad + heroH), 16 * s, productBgArgb)

        val itemX = pad + heroW + 14 * s
        val itemW = width - pad - itemX
        val items = listOf(
            R.drawable.demo_item_coat, R.drawable.demo_item_top,
            R.drawable.demo_item_trousers, R.drawable.demo_item_loafers,
            R.drawable.demo_item_tote,
        )
        items.forEachIndexed { i, res ->
            val top = pad + i * (78 + 10) * s
            drawCropped(context, canvas, res,
                RectF(itemX, top, itemX + itemW, top + 78 * s), 10 * s, productBgArgb)
        }

        var y = pad + heroH + 16 * s
        canvas.drawRect(pad, y, width - pad, y + s, Paint().apply { color = dividerArgb })
        y += s + 14 * s
        val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondaryArgb; textSize = 12 * s
        }
        canvas.drawText("今 日 搭 配", pad, y + 12 * s, caption)
        y += 18 * s + 7 * s
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimaryArgb; textSize = 17 * s
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("驼色大衣配奶白针织，温柔又利落。", pad, y + 17 * s, title)
        y += 24 * s + 12 * s
        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondaryArgb; textSize = 12 * s; textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("文文衣橱", width - pad, y + 12 * s, brand)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentPinkArgb }
        val brandW = brand.measureText("文文衣橱")
        canvas.drawCircle(width - pad - brandW - 10 * s, y + 8 * s, 4 * s, dot)
        return bitmap
        } catch (e: Exception) {
            bitmap.recycle()
            throw e
        }
    }

    private fun drawCropped(
        context: Context, canvas: Canvas, resId: Int, dst: RectF, radius: Float, bgArgb: Int,
    ) {
        val clip = android.graphics.Path().apply {
            addRoundRect(dst, radius, radius, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(dst, Paint().apply { color = bgArgb })
        val src = BitmapFactory.decodeResource(context.resources, resId)
        if (src != null) {
            // 中心裁剪填满目标框，和页面 ContentScale.Crop 同口径
            val scale = maxOf(dst.width() / src.width, dst.height() / src.height)
            val cropW = (dst.width() / scale).toInt().coerceAtMost(src.width)
            val cropH = (dst.height() / scale).toInt().coerceAtMost(src.height)
            val left = (src.width - cropW) / 2
            val top = (src.height - cropH) / 2
            try {
                canvas.drawBitmap(
                    src,
                    Rect(left, top, left + cropW, top + cropH),
                    dst,
                    Paint(Paint.FILTER_BITMAP_FLAG),
                )
            } finally {
                src.recycle()
            }
        }
        canvas.restore()
    }
}
