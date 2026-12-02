package dev.ebc.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/**
 * Dot-matrix text, drawn as a grid of circles lit from a small 5x7 bitmap font. Unlit cells are
 * drawn very faintly so the grid itself reads as texture rather than empty space.
 */
class DotMatrixView(
    context: Context,
    private val glyphs: String,
    private val cellPx: Int = Theme.dp(context, 6)
) : View(context) {

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.INK
        style = Paint.Style.FILL
    }
    private val unlit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.GHOST
        style = Paint.Style.FILL
    }
    private val radius = cellPx * 0.34f

    private val columns = (glyphs.length * (GLYPH_WIDTH + 1) - 1).coerceAtLeast(1)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(columns * cellPx, GLYPH_HEIGHT * cellPx)
    }

    override fun onDraw(canvas: Canvas) {
        for (index in glyphs.indices) {
            val rows = Font[glyphs[index].uppercaseChar()] ?: continue
            val originX = index * (GLYPH_WIDTH + 1)
            for (row in 0 until GLYPH_HEIGHT) {
                for (column in 0 until GLYPH_WIDTH) {
                    val bit = (rows[row] shr (GLYPH_WIDTH - 1 - column)) and 1 == 1
                    val cx = (originX + column) * cellPx + cellPx / 2f
                    val cy = row * cellPx + cellPx / 2f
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
            'E' to intArrayOf(0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b11111),
            'B' to intArrayOf(0b11110, 0b10001, 0b10001, 0b11110, 0b10001, 0b10001, 0b11110),
            'C' to intArrayOf(0b01110, 0b10001, 0b10000, 0b10000, 0b10000, 0b10001, 0b01110),
            'D' to intArrayOf(0b11110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b11110),
            'L' to intArrayOf(0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b11111),
            'I' to intArrayOf(0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b11111),
            'S' to intArrayOf(0b01111, 0b10000, 0b10000, 0b01110, 0b00001, 0b00001, 0b11110),
            'T' to intArrayOf(0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100),
            'N' to intArrayOf(0b10001, 0b11001, 0b10101, 0b10011, 0b10001, 0b10001, 0b10001),
            '0' to intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110),
            '1' to intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110),
            '2' to intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111),
            '3' to intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110),
            '.' to intArrayOf(0, 0, 0, 0, 0, 0b01100, 0b01100),
            ' ' to intArrayOf(0, 0, 0, 0, 0, 0, 0)
        )
    }
}
