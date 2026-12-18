package com.kivboard.android

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

internal fun Context.pixels(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()

internal fun Context.toolIcon(palette: KeyboardTheme, icon: Int, label: Int, action: () -> Unit) =
    ImageButton(this).apply {
        setImageResource(icon)
        setColorFilter(palette.ink)
        contentDescription = context.getString(label)
        setPadding(0, 0, 0, 0)
        setOnClickListener { action() }
        val style = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, style, true)
        setBackgroundResource(style.resourceId)
    }

@android.annotation.SuppressLint("ViewConstructor")
internal class ClipboardPanel(
    context: Context,
    private val palette: KeyboardTheme,
    private val history: ClipboardHistory,
    close: () -> Unit,
    private val paste: (String) -> Unit,
) : LinearLayout(context) {
    private val list = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply { addView(list) }
    private val clear = TextView(context).apply {
        setText(R.string.clip_clear)
        setTextColor(palette.ink)
        gravity = Gravity.CENTER
        setPadding(context.pixels(12), 0, context.pixels(12), 0)
        setOnClickListener { history.remove(null) }
    }
    private val toggle = Switch(context).apply {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = android.content.res.ColorStateList(states, intArrayOf(palette.accent, palette.letter))
        trackTintList = android.content.res.ColorStateList(states, intArrayOf(palette.fill, 0xFF858B96.toInt()))
        contentDescription = context.getString(R.string.clip_title)
        setOnClickListener { history.enable(isChecked) }
    }

    init {
        visibility = GONE
        orientation = VERTICAL
        setBackgroundColor(palette.surface)
        val size = context.pixels(48)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(context.toolIcon(palette, R.drawable.tool_back, R.string.emoji_letters, close), size, size)
            addView(TextView(context).apply {
                setText(R.string.clip_title)
                setTextColor(palette.ink)
                textSize = 17f
            }, LayoutParams(0, -2, 1f))
            addView(toggle, -2, size)
            addView(clear, -2, size)
        }, -1, size)
        addView(scroll, LayoutParams(-1, 0, 1f))
    }

    fun show(height: Int) {
        history.capture()
        layoutParams = layoutParams.apply { this.height = height }
        visibility = VISIBLE
        scroll.scrollTo(0, 0)
        refresh()
    }

    fun hide() {
        visibility = GONE
        list.removeAllViews()
    }

    fun refresh() {
        if (visibility != VISIBLE) return
        list.removeAllViews()
        toggle.isChecked = history.enabled
        clear.visibility = if (history.items.isEmpty()) INVISIBLE else VISIBLE
        val gap = context.pixels(8)
        list.setPadding(gap, 0, gap, gap * 4)
        list.addView(TextView(context).apply {
            setText(R.string.clip_paste)
            setTextColor(palette.ink)
            textSize = 16f
            gravity = Gravity.CENTER
            minHeight = context.pixels(48)
            background = GradientDrawable().apply {
                cornerRadius = gap * 1.5f
                setColor(palette.fill)
            }
            setOnClickListener {
                val text = history.currentText()
                if (text != null) paste(text)
                else android.widget.Toast.makeText(context, R.string.clip_no_text, android.widget.Toast.LENGTH_SHORT).show()
            }
        })
        list.addView(TextView(context).apply {
            setText(when {
                !history.enabled -> R.string.clip_off
                history.items.isEmpty() -> R.string.clip_empty
                else -> R.string.clip_hint
            })
            setTextColor(palette.ink)
            textSize = 14f
            setPadding(gap, gap, gap, gap)
        })
        for (clip in history.items) {
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = gap * 1.5f
                    setColor(palette.letter)
                }
                addView(TextView(context).apply {
                    text = clip.text
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                    textSize = 16f
                    gravity = Gravity.CENTER_VERTICAL
                    setTextColor(palette.ink)
                    minHeight = context.pixels(52)
                    setPadding(gap * 2, gap, gap, gap)
                    setOnClickListener { paste(clip.text) }
                }, LayoutParams(0, -2, 1f))
                val size = context.pixels(48)
                val pinLabel = if (clip.pinned) R.string.unpin_clip else R.string.pin_clip
                addView(context.toolIcon(palette, R.drawable.tool_pin, pinLabel) {
                    history.pin(clip)
                }.apply {
                    alpha = if (clip.pinned) 1f else 0.55f
                    if (clip.pinned) setColorFilter(palette.accentText)
                    rotation = if (clip.pinned) 0f else 35f
                }, size, size)
                addView(context.toolIcon(palette, R.drawable.tool_delete, R.string.clip_delete) {
                    history.remove(clip)
                }, size, size)
            }
            list.addView(row, LayoutParams(-1, -2).apply { bottomMargin = gap })
        }
    }
}
