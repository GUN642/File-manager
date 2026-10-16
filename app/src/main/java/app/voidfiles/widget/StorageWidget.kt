package app.voidfiles.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.StatFs
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import app.voidfiles.MainActivity
import app.voidfiles.R
import app.voidfiles.data.Storage
import app.voidfiles.ui.formatSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Home screen widget: internal storage as a Nothing-style ring of dots. Tapping it opens VOID Files. */
class StorageWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        update(context, manager, id)
    }

    companion object {
        private const val RED = 0xFFD71921.toInt()

        /** Redraws all placed widgets, e.g. after files were copied or deleted. */
        fun updateAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, StorageWidget::class.java))
                ids.forEach { update(context, manager, it) }
            }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val opts = manager.getAppWidgetOptions(id)
            val density = context.resources.displayMetrics.density
            // Portrait home screen: width = MIN_WIDTH, height = MAX_HEIGHT.
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 160
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: 160
            val w = (wDp * density).toInt().coerceIn(120, 1100)
            val h = (hDp * density).toInt().coerceIn(80, 1100)

            val views = RemoteViews(context.packageName, R.layout.widget_storage)
            views.setImageViewBitmap(R.id.widget_image, render(context, w, h, density))
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_image, open)
            manager.updateAppWidget(id, views)
        }

        private fun render(context: Context, w: Int, h: Int, density: Float): Bitmap {
            val stat = runCatching { StatFs(Storage.primaryRoot.absolutePath) }.getOrNull()
            val total = stat?.totalBytes ?: 0L
            val free = stat?.availableBytes ?: 0L
            val fraction = if (total > 0) (total - free).toFloat() / total else 0f

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = Color.BLACK
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 26 * density, 26 * density, paint)

            val dot: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.doto) }.getOrNull() ?: Typeface.DEFAULT_BOLD
            val mono: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.space_mono) }.getOrNull() ?: Typeface.MONOSPACE
            val pad = 14 * density
            val wide = w > h * 1.5f

            val ringSize = if (wide) h - pad * 2 else min(w - pad * 2, h * 0.68f)
            val cx = if (wide) pad + ringSize / 2 else w / 2f
            val cy = if (wide) h / 2f else pad + ringSize / 2
            drawRing(canvas, paint, cx, cy, ringSize / 2, fraction)

            // Percentage in the ring centre, dot-matrix style.
            paint.typeface = dot
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = ringSize * 0.26f
            canvas.drawText("${(fraction * 100).toInt()}%", cx, cy + paint.textSize * 0.35f, paint)

            paint.typeface = mono
            paint.color = 0xFF8C8C8C.toInt()
            if (wide) {
                val x = pad * 2 + ringSize
                paint.textAlign = Paint.Align.LEFT
                paint.typeface = dot
                paint.color = Color.WHITE
                paint.textSize = (h * 0.16f).coerceAtMost(26 * density)
                canvas.drawText("INTERN", x, h * 0.40f, paint)
                paint.typeface = mono
                paint.color = 0xFF8C8C8C.toInt()
                paint.textSize = (h * 0.11f).coerceAtMost(14 * density)
                canvas.drawText("${formatSize(free)} frei", x, h * 0.62f, paint)
                canvas.drawText("von ${formatSize(total)}", x, h * 0.62f + paint.textSize * 1.4f, paint)
            } else {
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = ((h - ringSize - pad) * 0.30f).coerceIn(9 * density, 14 * density)
                canvas.drawText("${formatSize(free)} frei", w / 2f, pad + ringSize + (h - pad - ringSize) * 0.62f, paint)
            }
            return bmp
        }

        /** Ring of dots: white = used, grey = free, a red dot marks where "used" ends. */
        private fun drawRing(canvas: Canvas, paint: Paint, cx: Float, cy: Float, radius: Float, fraction: Float) {
            val dots = 36
            val dotR = radius * 0.075f
            val ringR = radius - dotR
            val filled = (fraction.coerceIn(0f, 1f) * dots).toInt()
            for (i in 0 until dots) {
                val angle = -PI / 2 + 2 * PI * i / dots
                paint.color = when {
                    i == filled - 1 -> RED
                    i < filled -> Color.WHITE
                    else -> 0xFF333333.toInt()
                }
                canvas.drawCircle(cx + (ringR * cos(angle)).toFloat(), cy + (ringR * sin(angle)).toFloat(), dotR, paint)
            }
        }
    }
}
