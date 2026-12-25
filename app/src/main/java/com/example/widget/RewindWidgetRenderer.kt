package com.example.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.domain.DurationFormatter
import kotlin.math.roundToInt

enum class RewindWidgetKind(
    val label: String,
    val accentColor: Int,
    val destinationExtra: String,
    val requestCode: Int
) {
    TODAY_WASTED(
        label = "Today wasted",
        accentColor = 0xFFFF4567.toInt(),
        destinationExtra = RewindWidgetDestinations.DEST_HOME,
        requestCode = 4101
    ),
    YEAR_WASTED(
        label = "Year wasted",
        accentColor = 0xFFFF4567.toInt(),
        destinationExtra = RewindWidgetDestinations.DEST_ANALYTICS_YEAR,
        requestCode = 4102
    ),
    YEAR_PRODUCTIVE(
        label = "Year productive",
        accentColor = 0xFF22C58B.toInt(),
        destinationExtra = RewindWidgetDestinations.DEST_ANALYTICS_YEAR,
        requestCode = 4103
    )
}

object RewindWidgetDestinations {
    const val EXTRA_WIDGET_DESTINATION = "extra_widget_destination"
    const val DEST_HOME = "home"
    const val DEST_ANALYTICS_YEAR = "analytics_year"
}

data class WidgetMetricSnapshot(
    val minutes: Int,
    val sharePercent: Int
)

object RewindWidgetRenderer {

    private const val RING_BITMAP_PX = 138

    fun buildRemoteViews(
        context: Context,
        kind: RewindWidgetKind,
        metric: WidgetMetricSnapshot
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_frosted_pill)
        val formattedDuration = DurationFormatter.formatWidgetCompact(metric.minutes)
        val clampedPct = metric.sharePercent.coerceIn(0, 100)

        views.setTextViewText(R.id.widget_label, kind.label)
        views.setTextViewText(R.id.widget_value, formattedDuration)

        val ringBitmap = drawShareRingBitmap(
            percent = clampedPct,
            accentColor = kind.accentColor
        )
        views.setImageViewBitmap(R.id.widget_ring, ringBitmap)
        views.setContentDescription(
            R.id.widget_ring,
            "${kind.label}: $formattedDuration, $clampedPct percent of screen time"
        )

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(RewindWidgetDestinations.EXTRA_WIDGET_DESTINATION, kind.destinationExtra)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            kind.requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_pill_root, pendingIntent)

        return views
    }

    private fun drawShareRingBitmap(percent: Int, accentColor: Int): Bitmap {
        val size = RING_BITMAP_PX
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val strokeWidth = 16f
        val inset = strokeWidth / 2f + 4f
        val oval = RectF(inset, inset, size - inset, size - inset)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            color = 0x33FFFFFF
        }
        canvas.drawOval(oval, trackPaint)

        if (percent > 0) {
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                this.strokeWidth = strokeWidth
                color = accentColor
            }
            val sweep = ((percent / 100f) * 360f).coerceIn(10f, 360f)
            canvas.drawArc(oval, -90f, sweep, false, arcPaint)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(238, 255, 255, 255)
            textAlign = Paint.Align.CENTER
            textSize = 29f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baselineY = (size / 2f) - ((fm.ascent + fm.descent) / 2f)
        canvas.drawText("${percent}%", size / 2f, baselineY, textPaint)

        return bitmap
    }

    fun computePercent(partMinutes: Int, totalMinutes: Int): Int {
        if (totalMinutes <= 0 || partMinutes <= 0) return 0
        return ((partMinutes.toFloat() / totalMinutes.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }
}
