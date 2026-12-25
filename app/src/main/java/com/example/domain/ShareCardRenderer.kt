package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ShareCardRenderer {

    fun renderWrappedCard(isAnnual: Boolean, stats: UsageAggregate, periodTitle: String? = null): Bitmap {
        val width = 1080
        val height = 1080
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                if (isAnnual) intArrayOf(Color.parseColor("#1B0938"), Color.parseColor("#C81D77"), Color.parseColor("#FF6B2B"))
                else intArrayOf(Color.parseColor("#0D0D0D"), Color.parseColor("#0B3B24"), Color.parseColor("#1ED760")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle geometric decorative circle
        val decoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 34f
        }
        canvas.drawCircle(930f, 170f, 220f, decoPaint)
        canvas.drawCircle(160f, 940f, 190f, decoPaint)

        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val edition = periodTitle?.takeIf { it.isNotBlank() }?.let { "${it.uppercase()} WRAPPED" }
            ?: if (isAnnual) "ANNUAL WRAPPED" else "MONTHLY WRAPPED"
        canvas.drawText("REWIND · $edition", 78f, 128f, kickerPaint)

        val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 112f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(DurationFormatter.formatMinutes(stats.wastedMinutes), 78f, 340f, bigPaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText("vanished into wasted apps", 78f, 412f, subPaint)

        // Glass stat panel
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(58, 0, 0, 0)
        }
        val rect = RectF(78f, 540f, width - 78f, 890f)
        canvas.drawRoundRect(rect, 44f, 44f, panelPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        // Row 1
        canvas.drawText("TOTAL SCREEN TIME", 130f, 622f, labelPaint)
        canvas.drawText(DurationFormatter.formatMinutes(stats.totalMinutes), 130f, 682f, valPaint)

        canvas.drawText("PRODUCTIVE TIME", 580f, 622f, labelPaint)
        canvas.drawText(DurationFormatter.formatMinutes(stats.productiveMinutes), 580f, 682f, valPaint)

        // Row 2
        canvas.drawText("TOP DISTRACTION", 130f, 774f, labelPaint)
        canvas.drawText(stats.topWastedApp?.app?.appName ?: "None", 130f, 834f, valPaint)

        canvas.drawText("PHONE UNLOCKS", 580f, 774f, labelPaint)
        canvas.drawText("%,d".format(stats.unlocks), 580f, 834f, valPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = 28f
        }
        canvas.drawText("Total Screen Time ≠ Wasted Time · REWIND", 78f, 995f, footerPaint)

        return bitmap
    }

    fun shareBitmap(context: Context, bitmap: Bitmap, fileName: String): Boolean {
        return runCatching {
            val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share REWIND Wrapped").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
