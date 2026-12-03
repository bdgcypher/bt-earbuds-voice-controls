package dev.ebc.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/**
 * Dot-matrix text, drawn as a grid of circles lit from a small 5x7 bitmap font. Unlit cells are
 * drawn very faintly so the grid itself reads as texture rather than empty space.
 *
 * With [fitWidth] the cell shrinks until the text fits the measured width, so a long state word
 * ("LISTENING") and a short one ("IDLE") sit on the same panel without re-laying out by hand.
 */
class DotMatrixView(
    context: Context,
    text: String,
    private val maxCellPx: Int = Theme.dp(context, 6),
    private val fitWidth: Boolean = false,
    ink: Int = Theme.INK
) : View(context) {

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.FILL
    }
    private val unlit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.GHOST
        style = Paint.Style.FILL
    }

    private var cell = maxCellPx

    var text: String = text
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    /** Ink for the lit dots; unlit dots stay at the faint grid tone. */
    var ink: Int
        get() = lit.color
        set(value) {
            lit.color = value
            invalidate()
        }

    private val columns: Int
        get() = (text.length * (GLYPH_WIDTH + 1) - 1).coerceAtLeast(1)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val natural = maxCellPx
        cell = if (fitWidth && available > 0) minOf(natural, available / columns) else natural
        cell = cell.coerceAtLeast(2)
        setMeasuredDimension(
            columns * cell + paddingLeft + paddingRight,
            GLYPH_HEIGHT * cell + paddingTop + paddingBottom
        )
    }

    override fun onDraw(canvas: Canvas) {
        val originX = paddingLeft + ((width - paddingLeft - paddingRight) - columns * cell) / 2f
        val originY = paddingTop.toFloat()
        val radius = cell * 0.34f
        for (index in text.indices) {
            val rows = Font[text[index].uppercaseChar()] ?: continue
            val glyphX = originX + index * (GLYPH_WIDTH + 1) * cell
            for (row in 0 until GLYPH_HEIGHT) {
                for (column in 0 until GLYPH_WIDTH) {
                    val bit = (rows[row] shr (GLYPH_WIDTH - 1 - column)) and 1 == 1
                    val cx = glyphX + column * cell + cell / 2f
                    val cy = originY + row * cell + cell / 2f
                    canvas.drawCircle(cx, cy, radius, if (bit) lit else unlit)
                }
            }
        }
    }

    private companion object {
        const val GLYPH_WIDTH = 5
        const val GLYPH_HEIGHT = 7

        /** 5x7 bitmaps, one int per row, most significant bit leftmost. */
        val Font: Map<Char, IntArray> = mapOf(
            'W' to intArrayOf(0b10001, 0b10001, 0b10001, 0b10101, 0b10101, 0b11011, 0b10001),
            'E' to intArrayOf(0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b11111),
            'B' to intArrayOf(0b11110, 0b10001, 0b10001, 0b11110, 0b10001, 0b10001, 0b11110),
            'C' to intArrayOf(0b01110, 0b10001, 0b10000, 0b10000, 0b10000, 0b10001, 0b01110),
            'D' to intArrayOf(0b11110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b11110),
            'L' to intArrayOf(0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b11111),
            'I' to intArrayOf(0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b11111),
            'S' to intArrayOf(0b01111, 0b10000, 0b10000, 0b01110, 0b00001, 0b00001, 0b11110),
            'T' to intArrayOf(0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100),
            'N' to intArrayOf(0b10001, 0b11001, 0b10101, 0b10011, 0b10001, 0b10001, 0b10001),
            'G' to intArrayOf(0b01110, 0b10001, 0b10000, 0b10111, 0b10001, 0b10001, 0b01111),
            '0' to intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110),
            '1' to intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110),
            '2' to intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111),
            '3' to intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110),
            '.' to intArrayOf(0, 0, 0, 0, 0, 0b01100, 0b01100),
            ' ' to intArrayOf(0, 0, 0, 0, 0, 0, 0)
        )
    }
}
