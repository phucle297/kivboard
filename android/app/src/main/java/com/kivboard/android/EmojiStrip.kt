package com.kivboard.android

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.TextView
import kotlin.math.roundToInt

internal class EmojiSection(val key: String, val title: String, val items: List<Emoji>)

// Each section fills its columns from top to bottom and starts on a new column.
internal class EmojiColumns(private val counts: List<Int>, val rows: Int, private val cell: Int, private val gap: Int,
    private val least: Int = 1) {
    private val starts = IntArray(counts.size + 1)

    init {
        for (i in counts.indices) starts[i + 1] = starts[i] + columns(i)
    }

    val width get() = left(counts.size) - if (counts.size > 1) gap else 0
    fun columns(section: Int) = ((counts[section] + rows - 1) / rows).coerceAtLeast(least)
    fun left(section: Int) = starts[section] * cell + section * gap
    fun right(section: Int) = left(section) + columns(section) * cell

    // The section that owns this position. The gap belongs to the one before it.
    fun sectionAt(x: Int) = counts.indices.lastOrNull { left(it) <= x } ?: 0

    fun forEachCell(from: Int, to: Int, visit: (section: Int, item: Int, x: Int, row: Int) -> Unit) {
        for (section in counts.indices) {
            val left = left(section)
            if (left >= to || right(section) <= from) continue
            val first = ((from - left) / cell).coerceAtLeast(0)
            val last = ((to - 1 - left) / cell).coerceAtMost(columns(section) - 1)
            for (column in first..last) for (row in 0 until rows) {
                val item = column * rows + row
                if (item < counts[section]) visit(section, item, left + column * cell, row)
            }
        }
    }
}

// Every category in one sideways strip. Only the emoji near the screen have views.
@android.annotation.SuppressLint("ViewConstructor")
internal class EmojiStrip(
    context: Context,
    private val ink: Int,
    private val describe: (Emoji) -> String,
    private val tap: (Emoji) -> Unit,
    private val hold: (Emoji) -> Boolean,
    private val moved: (String) -> Unit,
) : HorizontalScrollView(context) {
    private val edge = dp(6)
    // Eight across a phone held upright.
    private val cellWidth = resources.configuration.let {
        if (it.smallestScreenWidthDp < 600 && it.orientation == Configuration.ORIENTATION_PORTRAIT)
            (resources.displayMetrics.widthPixels - 2 * edge) / 8 else dp(50)
    }
    private val cellHeight = dp(42)
    private val titleHeight = dp(28)
    private var sections = emptyList<EmojiSection>()
    private var columns = EmojiColumns(emptyList(), 1, cellWidth, 0)
    private var titled = false
    private var pending: Int? = null
    private var current: String? = null
    private val shown = HashMap<Emoji, TextView>()
    private val spare = ArrayList<TextView>()
    private val ripple = android.util.TypedValue().also {
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true)
    }.resourceId
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        alpha = 120
        textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
        typeface = Typeface.DEFAULT_BOLD
    }

    private inner class Strip : ViewGroup(context) {
        init { setWillNotDraw(false) }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
            setMeasuredDimension(columns.width + 2 * edge, MeasureSpec.getSize(heightMeasureSpec))

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) = fill()

        // The title of the section at the left edge stays in view until its last emoji.
        override fun onDraw(canvas: Canvas) {
            if (!titled) return
            val scroll = this@EmojiStrip.scrollX
            for ((i, section) in sections.withIndex()) {
                val left = columns.left(i) + edge
                val right = columns.right(i) + edge
                if (right <= scroll || left >= scroll + this@EmojiStrip.width) continue
                val x = maxOf(left, scroll + edge).toFloat() + dp(8)
                canvas.save()
                canvas.clipRect(left, 0, right, titleHeight)
                canvas.drawText(section.title.uppercase(), x, titleHeight - dp(8).toFloat(), titlePaint)
                canvas.restore()
            }
        }

        fun clear() {
            for (view in shown.values) retire(view)
            shown.clear()
        }

        private fun retire(view: TextView) {
            view.visibility = INVISIBLE
            spare.add(view)
        }

        fun fill() {
            val from = this@EmojiStrip.scrollX - edge - cellWidth
            val to = from + this@EmojiStrip.width + 2 * cellWidth
            val cells = ArrayList<Pair<Emoji, Int>>()
            // An emoji can be both recent and in its own category, so show() marks the recent copy.
            columns.forEachCell(from, to) { section, item, x, row ->
                cells.add(sections[section].items[item] to (x shl 4 or row))
            }
            val wanted = cells.mapTo(HashSet()) { it.first }
            val old = shown.entries.iterator()
            while (old.hasNext()) {
                val (emoji, view) = old.next()
                if (emoji in wanted) continue
                old.remove()
                retire(view)
            }
            for ((emoji, place) in cells) {
                val view = shown.getOrPut(emoji) { take(emoji) }
                val x = (place shr 4) + edge
                val y = (place and 15) * cellHeight + if (titled) titleHeight else 0
                if (view.left == x && view.top == y && view.width == cellWidth && !view.isLayoutRequested) continue
                view.measure(MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(cellHeight, MeasureSpec.EXACTLY))
                view.layout(x, y, x + cellWidth, y + cellHeight)
            }
        }

        private fun take(emoji: Emoji): TextView {
            val view = spare.removeLastOrNull() ?: TextView(context).apply {
                gravity = Gravity.CENTER
                textSize = 30f
                // The default text color is translucent and would fade the emoji.
                setTextColor(ink)
                includeFontPadding = false
                setPadding(0, 0, 0, 0)
                setBackgroundResource(ripple)
                setOnClickListener { tap(it.tag as Emoji) }
                setOnLongClickListener { hold(it.tag as Emoji) }
                addViewInLayout(this, -1, LayoutParams(cellWidth, cellHeight), true)
            }
            view.tag = emoji
            view.text = emoji.glyph
            view.contentDescription = describe(emoji)
            view.visibility = VISIBLE
            return view
        }
    }

    private val strip = Strip()

    init {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(strip, LayoutParams(-2, -1))
    }

    fun paneHeight(rows: Int, titled: Boolean) = rows * cellHeight + if (titled) titleHeight else 0

    fun show(sections: List<EmojiSection>, rows: Int, titled: Boolean, scroll: Int) {
        // Copies keep a recent emoji apart from the same one in its category.
        this.sections = sections.map { section ->
            if (section.key == RECENT) EmojiSection(section.key, section.title, section.items.map { it.copy(group = RECENT) })
            else section
        }
        this.titled = titled
        columns = EmojiColumns(sections.map { it.items.size }, rows, cellWidth, dp(14),
            // Room for the title over a few recent emoji.
            least = if (titled) 2 else 1)
        strip.clear()
        stopScroll()
        pending = scroll
        current = null
        strip.requestLayout()
        strip.invalidate()
    }

    // Replaces the position given to show(), before it is laid out.
    fun resume(scroll: Int) { pending = scroll }

    // The first call replaces a fling, the second ends that scroll at once.
    // fling(0) would pull the strip back here on the next frame.
    private fun stopScroll() = repeat(2) { smoothScrollBy(0, 0) }

    fun has(key: String) = sections.any { it.key == key }

    fun startOf(key: String) = sections.indexOfFirst { it.key == key }.let { if (it < 0) 0 else columns.left(it) }

    fun endOf(key: String) = sections.indexOfFirst { it.key == key }.let { if (it < 0) 0 else columns.right(it) + edge }

    fun jump(key: String) {
        stopScroll()
        val target = startOf(key)
        if (isLayoutRequested) pending = target else scrollTo(target, 0)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        pending?.let {
            pending = null
            scrollTo(it, 0)
        }
        strip.fill()
        report()
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (pending != null) return
        strip.fill()
        if (titled) strip.invalidate()
        report()
    }

    private fun report() {
        val key = sections.getOrNull(columns.sectionAt(scrollX + cellWidth / 2))?.key ?: return
        if (key == current) return
        current = key
        moved(key)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
