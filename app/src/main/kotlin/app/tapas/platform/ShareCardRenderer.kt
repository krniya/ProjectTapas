package app.tapas.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import app.tapas.R
import app.tapas.domain.CardLook
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatKind
import app.tapas.domain.MilestoneCard
import app.tapas.domain.ShareCard
import app.tapas.domain.StreakCard
import app.tapas.domain.ShareCards
import app.tapas.domain.WeekCard
import app.tapas.ui.components.heatLevel
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Colours of one card look. [ramp] runs from an empty bead (0) to a fully kept one (4). */
private class Palette(
    val ground: Int,
    val ink: Int,
    val muted: Int,
    val ramp: IntArray,
    val outline: Int,
    val guru: Int,
)

private fun rgb(hex: Long) = (0xFF000000 or hex).toInt()

private fun paletteOf(look: CardLook) = when (look) {
    CardLook.Indigo -> Palette(
        ground = rgb(0x1C2A5C), ink = rgb(0xF3F5FA), muted = rgb(0xC9D0E2),
        ramp = intArrayOf(rgb(0x2C3A6E), rgb(0x4A5C93), rgb(0x6F80AD), rgb(0xA9B4CF), rgb(0xE6E9F2)),
        outline = rgb(0x6F80AD), guru = rgb(0xE0A21B),
    )
    CardLook.Paper -> Palette(
        ground = rgb(0xEDEFF3), ink = rgb(0x1C2541), muted = rgb(0x55607A),
        ramp = intArrayOf(rgb(0xDDE1EA), rgb(0xA9B4CF), rgb(0x6F80AD), rgb(0x3D4F85), rgb(0x1C2A5C)),
        outline = rgb(0xA9B4CF), guru = rgb(0xA86F00),
    )
    CardLook.Night -> Palette(
        ground = rgb(0x0F1426), ink = rgb(0xE6E9F2), muted = rgb(0xA3ABC2),
        ramp = intArrayOf(rgb(0x232B47), rgb(0x34426E), rgb(0x5165A0), rgb(0x7E93CF), rgb(0xC3D0F5)),
        outline = rgb(0x5165A0), guru = rgb(0xF0B83A),
    )
}

/** Words on a card, resolved by the caller so the renderer stays free of string lookups. */
data class CardText(
    val headline: String,
    val subline: String?,
    val footer: String,
    /** "days" or "weeks" under the milestone number. */
    val unit: String = "",
    /** Week card: format for the line shown when habits don't fit, such as "and %d more". */
    val more: String = "+%d",
)

/**
 * Draws a share card as a 1080 × 1920 image (Instagram's story size). Everything is laid out
 * on a 360 × 640 design grid and scaled by 3, matching the design canvas. Vertical padding
 * keeps text out of the areas Instagram covers with its own controls.
 */
class ShareCardRenderer(context: Context, private val locale: Locale = Locale.getDefault()) {
    private val display: Typeface = ResourcesCompat.getFont(context, R.font.gotu_regular) ?: Typeface.SERIF
    private val body: Typeface = ResourcesCompat.getFont(context, R.font.hanken_grotesk) ?: Typeface.SANS_SERIF

    fun render(card: ShareCard, look: CardLook, text: CardText, scale: Float = 3f): Bitmap {
        val bitmap = createBitmap((W * scale).toInt(), (H * scale).toInt())
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        val p = paletteOf(look)
        canvas.drawColor(p.ground)
        drawBrand(canvas, p, card)
        when (card) {
            is StreakCard -> drawStreak(canvas, p, card, text)
            is MilestoneCard -> drawMilestone(canvas, p, card, text)
            is WeekCard -> drawWeek(canvas, p, card, text)
        }
        drawFooter(canvas, p, text.footer)
        return bitmap
    }

    // --- Parts -------------------------------------------------------------------------

    private fun drawBrand(canvas: Canvas, p: Palette, card: ShareCard) {
        canvas.drawText("तपस्", PAD, TOP + 20f, paint(display, 20f, p.muted))
        val date = card.today.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
        canvas.drawText(date, W - PAD, TOP + 18f, paint(body, 13f, p.muted, align = Paint.Align.RIGHT))
    }

    private fun drawFooter(canvas: Canvas, p: Palette, footer: String) {
        val y = H - BOTTOM
        val f = paint(body, 13f, p.muted)
        canvas.drawText(footer, PAD + 18f, y, f)
        guru(canvas, p, PAD + 5f, y - 5f, 5f)
    }

    private fun drawStreak(canvas: Canvas, p: Palette, card: StreakCard, text: CardText) {
        val number = card.count.toString()
        val size = if (number.length <= 3) 132f else 104f
        canvas.drawText(number, PAD - 4f, 250f, paint(display, size, p.ink))
        val bottom = block(canvas, text.headline, 270f, paint(body, 20f, p.ink, bold = true))
        text.subline?.let { block(canvas, it, bottom + 6f, paint(body, 15f, p.muted)) }

        // Bead grid: one column per week, newest on the right.
        val cols = card.weeks.size
        val gridW = W - 2 * PAD
        val step = gridW / cols
        val r = step * 0.38f
        val top = 380f
        card.weeks.forEachIndexed { c, week ->
            week.days.forEachIndexed { row, d ->
                bead(canvas, p, d, PAD + step * (c + 0.5f), top + step * (row + 0.5f), r)
            }
        }
    }

    private fun drawMilestone(canvas: Canvas, p: Palette, card: MilestoneCard, text: CardText) {
        val cx = W / 2
        val cy = 250f
        val radius = 122f
        val beads = 108
        val filled = min(card.count, beads)
        for (i in 0 until beads) {
            // Start beside the guru bead at the bottom and go clockwise.
            val a = Math.PI / 2 + 2 * Math.PI * (i + 1) / (beads + 1)
            val x = cx + radius * cos(a).toFloat()
            val y = cy + radius * sin(a).toFloat()
            if (i < filled) {
                canvas.drawCircle(x, y, 3.3f, fill(p.ramp[4]))
            } else {
                canvas.drawCircle(x, y, 2.6f, stroke(p.outline, 1f))
            }
        }
        val g = RectF(cx - 6f, cy + radius - 6f, cx + 6f, cy + radius + 12f)
        canvas.drawRoundRect(g, 5f, 5f, fill(p.guru))

        val number = card.count.toString()
        canvas.drawText(number, cx, cy + 22f, paint(display, if (number.length <= 3) 72f else 56f, p.ink, align = Paint.Align.CENTER))
        canvas.drawText(text.unit, cx, cy + 46f, paint(body, 14f, p.muted, align = Paint.Align.CENTER))

        val bottom = block(canvas, text.headline, 420f, paint(display, 26f, p.ink), Layout.Alignment.ALIGN_CENTER)
        text.subline?.let { block(canvas, it, bottom + 8f, paint(body, 14f, p.muted), Layout.Alignment.ALIGN_CENTER) }
    }

    private fun drawWeek(canvas: Canvas, p: Palette, card: WeekCard, text: CardText) {
        canvas.drawText(text.headline, PAD, 150f, paint(display, 36f, p.ink))
        text.subline?.let { canvas.drawText(it, PAD, 178f, paint(body, 15f, p.muted)) }

        val beadStep = 26f
        val beadsLeft = W - PAD - beadStep * 7
        val dayPaint = paint(body, 11f, p.muted, align = Paint.Align.CENTER)
        for (i in 0 until 7) {
            val label = card.weekStart.plusDays(i.toLong()).dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
            canvas.drawText(label, beadsLeft + beadStep * (i + 0.5f), 228f, dayPaint)
        }
        val rows = card.rows.take(ShareCards.WEEK_ROWS)
        val namePaint = paint(body, 15f, p.ink, bold = true)
        rows.forEachIndexed { r, row ->
            val y = 258f + r * 44f
            val name = ellipsize(row.name, namePaint, beadsLeft - PAD - 10f)
            canvas.drawText(name, PAD, y + 5f, namePaint)
            row.days.forEachIndexed { i, d -> bead(canvas, p, d, beadsLeft + beadStep * (i + 0.5f), y, 9f) }
        }
        val more = card.rows.size - rows.size
        if (more > 0) {
            canvas.drawText(text.more.format(locale, more), PAD, 258f + rows.size * 44f + 4f, paint(body, 13f, p.muted))
        }
    }

    // --- Drawing helpers ---------------------------------------------------------------

    private fun bead(canvas: Canvas, p: Palette, d: HeatDay?, x: Float, y: Float, r: Float) {
        if (d == null) return
        when (d.kind) {
            HeatKind.Scored -> canvas.drawCircle(x, y, r, fill(p.ramp[heatLevel(d.fraction)]))
            HeatKind.Rest -> canvas.drawCircle(x, y, r * 0.75f, stroke(p.guru, r * 0.3f))
            HeatKind.Future -> canvas.drawCircle(x, y, r * 0.8f, stroke(p.outline, 1f).apply { pathEffect = DashPathEffect(floatArrayOf(2f, 2f), 0f) })
            HeatKind.Outside -> canvas.drawCircle(x, y, r * 0.28f, fill(p.ramp[0]))
        }
        if (d.isToday) canvas.drawCircle(x, y, r + 2.5f, stroke(p.guru, 1.6f))
    }

    private fun guru(canvas: Canvas, p: Palette, x: Float, y: Float, r: Float) {
        canvas.drawRoundRect(RectF(x - r, y - r, x + r, y + r * 1.5f), r, r, fill(p.guru))
    }

    /** Draws wrapped text from [top] and returns its bottom. */
    private fun block(
        canvas: Canvas,
        text: String,
        top: Float,
        paint: TextPaint,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): Float {
        val width = (W - 2 * PAD).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setMaxLines(3)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(PAD, top)
        layout.draw(canvas)
        canvas.restore()
        return top + layout.height
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Float): String =
        android.text.TextUtils.ellipsize(text, paint, width, android.text.TextUtils.TruncateAt.END).toString()

    private fun paint(
        typeface: Typeface,
        size: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
    ) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = if (bold) Typeface.create(typeface, 600, false) else typeface
        textSize = size
        this.color = color
        textAlign = align
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    companion object {
        const val W = 360f
        const val H = 640f
        private const val PAD = 32f
        private const val TOP = 56f
        private const val BOTTOM = 72f
    }
}
