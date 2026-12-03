package dev.ebc.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Design tokens: pure black ground, white ink, grey supporting text, and red used only for things
 * that need attention (errors, the degraded audio route, the active command marker).
 */
object Theme {

    val BG = Color.parseColor("#000000")
    val INK = Color.parseColor("#FFFFFF")
    val BODY = Color.parseColor("#D6D6D6")
    val MUTED = Color.parseColor("#8A8A8A")
    val FAINT = Color.parseColor("#5A5A5A")
    val GHOST = Color.parseColor("#333333")
    val HAIRLINE = Color.parseColor("#2A2A2A")
    val ACCENT = Color.parseColor("#FF2D2D")

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    fun displayTypeface(): Typeface =
        Typeface.create("sans-serif-medium", Typeface.NORMAL)

    /** Small, wide-tracked, upper-case label — the reference UI's supporting voice. */
    fun label(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text.uppercase()
        setTextColor(MUTED)
        textSize = 10f
        letterSpacing = 0.2f
        typeface = displayTypeface()
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
    }

    fun value(context: Context, text: String, color: Int = BODY): TextView = TextView(context).apply {
        this.text = text
        setTextColor(color)
        textSize = 11.5f
        letterSpacing = 0.06f
        typeface = Typeface.MONOSPACE
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 2
    }

    fun hairline(context: Context): View = View(context).apply {
        setBackgroundColor(HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxOf(1, dp(context, 1))
        )
    }

    fun pillShape(context: Context, filled: Boolean, accent: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, 40).toFloat()
            if (filled) {
                setColor(if (accent) ACCENT else INK)
                setStroke(dp(context, 1), if (accent) ACCENT else INK)
            } else {
                setColor(Color.TRANSPARENT)
                setStroke(dp(context, 1), if (accent) ACCENT else HAIRLINE)
            }
        }

    /** A pill button: outline by default, inverting to white on press for feedback. */
    fun pill(
        context: Context,
        label: String,
        accent: Boolean = false,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label.uppercase()
        textSize = 10f
        letterSpacing = 0.18f
        typeface = displayTypeface()
        includeFontPadding = false
        gravity = Gravity.CENTER
        setTextColor(if (accent) ACCENT else INK)
        setPadding(dp(context, 16), dp(context, 11), dp(context, 16), dp(context, 11))
        background = pillShape(context, filled = false, accent = accent)
        isClickable = true
        isFocusable = true
        setOnClickListener {
            background = pillShape(context, filled = true, accent = accent)
            setTextColor(if (accent) Color.WHITE else BG)
            onClick()
            postDelayed({
                background = pillShape(context, filled = false, accent = accent)
                setTextColor(if (accent) ACCENT else INK)
            }, 140)
        }
    }

    /**
     * A wide capsule action: solid white with black ink when filled (the primary call to action),
     * an outline with red ink when `accent` marks the way out (stop listening).
     */
    fun button(
        context: Context,
        label: String,
        filled: Boolean,
        accent: Boolean = false,
        heightDp: Int = 56
    ): TextView = TextView(context).apply {
        text = label.uppercase()
        textSize = 11f
        letterSpacing = 0.22f
        typeface = displayTypeface()
        includeFontPadding = false
        gravity = Gravity.CENTER
        setTextColor(if (filled) BG else if (accent) ACCENT else INK)
        background = pillShape(context, filled = filled, accent = accent)
        isClickable = true
        isFocusable = true
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(context, heightDp)
        )
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.alpha = 0.62f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.alpha = 1f
            }
            false
        }
    }

    fun spacer(context: Context, widthDp: Int): View = View(context).apply {
        minimumWidth = dp(context, widthDp)
        layoutParams = LinearLayout.LayoutParams(dp(context, widthDp), 1)
    }
}

/**
 * A two-or-more-way toggle in the reference's style: one shared outlined capsule, the selected
 * segment inverted to solid white with black text.
 */
class Segmented(
    private val context: Context,
    private val options: List<String>,
    private val selected: () -> String,
    private val onPick: (String) -> Unit
) {

    val view: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        background = Theme.pillShape(context, filled = false)
        setPadding(Theme.dp(context, 3), Theme.dp(context, 3), Theme.dp(context, 3), Theme.dp(context, 3))
    }

    init {
        render()
    }

    fun render() {
        val current = selected()
        view.removeAllViews()
        options.forEach { option ->
            val active = option.equals(current, ignoreCase = true)
            view.addView(TextView(context).apply {
                text = option.uppercase()
                textSize = 9.5f
                letterSpacing = 0.16f
                typeface = Theme.displayTypeface()
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(
                    Theme.dp(context, 13), Theme.dp(context, 8),
                    Theme.dp(context, 13), Theme.dp(context, 8)
                )
                background = Theme.pillShape(context, filled = active)
                setTextColor(if (active) Theme.BG else Theme.MUTED)
                isClickable = true
                setOnClickListener {
                    onPick(option)
                    render()
                }
            })
        }
    }
}
