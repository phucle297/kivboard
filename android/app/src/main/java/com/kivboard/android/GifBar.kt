package com.kivboard.android

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Searches KLIPY only after the user opens this panel or presses the search key. */
@android.annotation.SuppressLint("ViewConstructor")
internal class GifBar(
    context: Context,
    private val palette: KeyboardTheme,
    private val apiKey: () -> String?,
    private val spell: (String) -> String,
    private val onOpen: (open: Boolean, searching: Boolean) -> Unit,
    private val send: (Gif) -> Unit,
) : LinearLayout(context) {
    private val main = Handler(Looper.getMainLooper())
    private var workers: ExecutorService? = null
    // Replies for an older search, tab or closed panel are dropped.
    private var generation = 0
    private var stickers = false
    private var typed = ""
    private var query = ""
    private var searching = false
    private var page = 0
    private var hasNext = false
    private var loading = false
    private val items = mutableListOf<Gif>()
    private val images = mutableMapOf<String, Drawable>()

    private val field = label(15f).apply {
        gravity = Gravity.CENTER_VERTICAL
        // An inset background replaces the padding, so it goes first.
        background = InsetDrawable(rounded(palette.letter), 0, context.pixels(5), 0, context.pixels(5))
        setPadding(context.pixels(12), 0, context.pixels(12), 0)
        setOnClickListener { search(!searching) }
    }
    private val gifTab = tab(R.string.gif_tab) { select(false) }
    private val stickerTab = tab(R.string.sticker_tab) { select(true) }
    private val status = label(15f).apply { gravity = Gravity.CENTER }
    private val grid = GridView(context).apply {
        numColumns = GridView.AUTO_FIT
        columnWidth = context.pixels(96)
        stretchMode = GridView.STRETCH_COLUMN_WIDTH
        horizontalSpacing = context.pixels(4)
        verticalSpacing = context.pixels(4)
        setPadding(context.pixels(6), 0, context.pixels(6), 0)
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val gif = items[position]
            return ((convertView as? ImageView) ?: ImageView(context).apply {
                layoutParams = AbsListView.LayoutParams(-1, context.pixels(88))
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = rounded(palette.letter)
            }).apply {
                contentDescription = gif.title
                tag = gif.preview.url
                val ready = images[gif.preview.url]
                setImageDrawable(ready)
                if (ready == null) load(gif.preview.url, this)
            }
        }
    }

    init {
        visibility = GONE
        orientation = VERTICAL
        setBackgroundColor(palette.surface)
        if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { _, insets ->
            updateBottomInset(insets)
            insets
        }
        val size = context.pixels(48)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(context.toolIcon(palette, R.drawable.tool_back, R.string.emoji_letters, ::close), size, size)
            addView(field, LayoutParams(0, size, 1f))
            addView(gifTab, -2, size)
            addView(stickerTab, -2, size)
        }, -1, size)
        addView(android.widget.FrameLayout(context).apply {
            addView(grid, -1, -1)
            addView(status, -1, -1)
        }, -1, context.pixels(224))
        addView(label(11f).apply {
            setText(R.string.gif_credit)
            gravity = Gravity.CENTER
        }, -1, context.pixels(20))
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, position, _ -> items.getOrNull(position)?.let(send) }
        grid.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, state: Int) = Unit
            override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) {
                if (visible > 0 && first + visible >= total && hasNext && !loading) fetch()
            }
        })
    }

    val isOpen get() = visibility == VISIBLE

    fun open() {
        if (isOpen) return
        visibility = VISIBLE
        workers = Executors.newFixedThreadPool(4)
        onOpen(true, false)
        restart()
    }

    fun close() {
        if (!isOpen) return
        visibility = GONE
        generation++
        workers?.shutdownNow()
        workers = null
        items.clear()
        images.clear()
        adapter.notifyDataSetChanged()
        typed = ""
        query = ""
        searching = false
        loading = false
        onOpen(false, false)
    }

    /** Keys go to the search field while it is open. */
    fun handle(key: Int): Boolean {
        if (!isOpen) return false
        if (!searching) {
            close()
            return false
        }
        when (key) {
            BACKSPACE -> typed = typed.dropLast(1)
            ENTER -> {
                query = spell(typed)
                search(false)
                restart()
                return true
            }
            LANGUAGE, HIDE_KEYBOARD, EMOJI, VOICE -> {
                close()
                return key == LANGUAGE
            }
            else -> if (key >= ' '.code) typed = (typed + key.toChar()).take(48)
        }
        render()
        return true
    }

    private fun search(active: Boolean) {
        searching = active
        if (active) typed = ""
        onOpen(true, active)
        render()
    }

    private fun select(sticker: Boolean) {
        if (stickers == sticker) return
        stickers = sticker
        restart()
    }

    private fun restart() {
        generation++
        items.clear()
        images.clear()
        adapter.notifyDataSetChanged()
        page = 0
        hasNext = false
        loading = false
        render()
        fetch()
    }

    private fun fetch() {
        val key = apiKey()
        if (key.isNullOrEmpty()) {
            status.setText(R.string.gif_no_key)
            status.visibility = VISIBLE
            return
        }
        val current = generation
        loading = true
        if (items.isEmpty()) {
            status.setText(R.string.loading)
            status.visibility = VISIBLE
        }
        val region = resources.configuration.locales[0].country
        val url = klipyUrl(key, stickers, query, page + 1, region)
        workers?.execute {
            val result = try {
                parseGifs(String(httpsRequest(url)))
            } catch (_: IOException) {
                null
            } catch (_: org.json.JSONException) {
                null
            }
            main.post {
                if (current != generation) return@post
                loading = false
                if (result == null) {
                    hasNext = false
                    status.setText(R.string.gif_failed)
                    status.visibility = if (items.isEmpty()) VISIBLE else GONE
                    return@post
                }
                page++
                hasNext = result.hasNext && result.items.isNotEmpty()
                items += result.items
                status.setText(R.string.emoji_empty)
                status.visibility = if (items.isEmpty()) VISIBLE else GONE
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun load(url: String, view: ImageView) {
        val current = generation
        workers?.execute {
            val image = try { decode(httpsRequest(url)) } catch (_: IOException) { null } ?: return@execute
            main.post {
                if (current != generation) return@post
                images[url] = image
                if (view.tag == url) view.setImageDrawable(image)
                (image as? Animatable)?.start()
            }
        }
    }

    @androidx.annotation.WorkerThread
    private fun decode(bytes: ByteArray): Drawable? = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
    } else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { BitmapDrawable(resources, it) }

    private fun render() {
        val text = if (searching) spell(typed) else query
        field.text = text.ifEmpty { context.getString(R.string.gif_search) }
        field.alpha = if (text.isEmpty()) 0.7f else 1f
        gifTab.isSelected = !stickers
        stickerTab.isSelected = stickers
        for (tab in listOf(gifTab, stickerTab)) tab.alpha = if (tab.isSelected) 1f else 0.6f
        val pane = grid.parent as View
        val height = context.pixels(if (searching) 92 else 224)
        if (pane.layoutParams.height != height) pane.layoutParams = pane.layoutParams.apply { this.height = height }
        if (Build.VERSION.SDK_INT >= 30) rootWindowInsets?.let(::updateBottomInset)
    }

    private fun updateBottomInset(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT < 30) return
        val bottom = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        setPadding(0, 0, 0, if (searching) 0 else bottom)
    }

    private fun label(size: Float) = TextView(context).apply {
        setTextColor(palette.ink)
        textSize = size
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun tab(title: Int, action: () -> Unit) = label(14f).apply {
        setText(title)
        gravity = Gravity.CENTER
        setPadding(context.pixels(10), 0, context.pixels(10), 0)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        cornerRadius = context.pixels(8).toFloat()
        setColor(color)
    }
}
