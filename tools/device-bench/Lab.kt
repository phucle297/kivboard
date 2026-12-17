package com.kivboard.android

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputType
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.util.Locale

class BaseEngine {
    external fun expandDictionary(seed: String?, data: String?)
    external fun loadVietnamese(seed: String)
    external fun complete(typed: String, vi: Boolean, predict: Boolean, context: String): String?
}

private val contexts = listOf(
    "xin" to "chào", "tôi muốn đặt" to "hàng", "chúc mừng sinh" to "nhật",
    "cảm" to "ơn", "điện" to "thoại", "hôm nay trời" to "đẹp",
    "mình muốn mua một chiếc" to "áo", "giao" to "hàng",
    "bàn" to "phím", "khi nào có" to "hàng", "bao nhiêu" to "tiền",
    "tôi đang học tiếng" to "việt", "số" to "điện", "phí vận" to "chuyển",
    "vui lòng kiểm tra" to "lại", "địa chỉ nhận" to "hàng",
    "thank" to "you", "would you like" to "to", "let me" to "know",
    "how are" to "you", "i would like" to "a", "see you" to "tomorrow",
    "can you please send" to "the", "i am on my" to "way",
    "for the first" to "time", "good" to "morning", "what do you" to "think",
    "we are going" to "to", "how much does it" to "cost",
    "i want to buy" to "something", "see" to "you", "thank you very" to "much"
)

private fun fmt(v: Double) = String.format(Locale.US, "%.1f", v)
private fun pad(a: Activity) = (20 * a.resources.displayMetrics.density).toInt()

// Only the lab keyboard and these sample editors share this process.
// No typed content, coordinates or timing records are persisted.
internal object DrawTiming {
    var release = 0L
    private val samples = mutableListOf<Long>()

    fun draw(): String? {
        val start = release
        release = 0
        val elapsed = SystemClock.uptimeMillis() - start
        if (start == 0L || elapsed !in 0..1000) return null
        if (samples.size == 256) samples.removeAt(0)
        samples.add(elapsed)
        val sorted = samples.sorted()
        return "UP → draw ms  n=${sorted.size}  p50=${sorted[sorted.size / 2]}  p95=${sorted[sorted.size * 95 / 100]}"
    }
}

class Lab : Activity() {
    private lateinit var output: TextView
    private var round = 0
    private var light = false
    private val records = mutableListOf<String>()
    private val store by lazy { getSharedPreferences("lab", MODE_PRIVATE) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        getSharedPreferences("typing", MODE_PRIVATE).edit()
            .putString("active_language","vi").putBoolean("vibrate", false).apply()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = pad(this@Lab)
            setPadding(p, p*2, p, p*3)
        }
        fun action(label: String, block: () -> Unit) {
            layout.addView(Button(this).apply { text = label; setOnClickListener { block() } })
        }
        output = TextView(this).apply {
            textSize = 16f
            setTextColor(0xff14223a.toInt())
            text = store.getString("last", "KivLab / 5019f25 vs candidate\n" + Build.MODEL + " / Android " + Build.VERSION.RELEASE)
        }
        layout.addView(output)
        action("Run A B B A") { start(false) }
        action("Smoke test") { start(true) }
        action("Enable keyboard") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        action("Choose keyboard") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        action("Open Shopee VN") {
            val launch = packageManager.getLaunchIntentForPackage("com.shopee.vn")
            try { startActivity(launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.shopee.vn"))) }
            catch (_: Exception) { Toast.makeText(this,"Shopee and Play Store unavailable",Toast.LENGTH_LONG).show() }
        }
        action("Keyboard settings") { startActivity(Intent(this, TypingSettings::class.java)) }
        val stats = TextView(this).apply { text = "Release to draw · type in a sample field" }
        layout.addView(stats)
        for (kind in listOf("Normal", "Search", "Filter", "Search URI")) {
            layout.addView(object : EditText(this@Lab) {
                private var changed = false
                override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                    super.onTextChanged(text, start, before, count)
                    changed = true
                }
                override fun onDraw(canvas: android.graphics.Canvas) {
                    super.onDraw(canvas)
                    if (changed && hasFocus()) {
                        changed = false
                        DrawTiming.draw()?.let { summary -> stats.post { stats.text = summary } }
                    }
                }
            }.apply {
                hint = kind
                isSingleLine = true
                inputType = InputType.TYPE_CLASS_TEXT or when (kind) {
                    "Filter" -> InputType.TYPE_TEXT_VARIATION_FILTER
                    "Search URI" -> InputType.TYPE_TEXT_VARIATION_URI
                    else -> 0
                }
                if (kind != "Normal") imeOptions = EditorInfo.IME_ACTION_SEARCH
            })
        }
        setContentView(ScrollView(this).apply {
            addView(layout)
            if (Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val ime = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom
                    if (ime != view.paddingBottom) {
                        view.setPadding(0, 0, 0, ime)
                        if (ime > 0) post { scrollTo(0, layout.height) }
                    }
                    insets
                }
            }
        })
    }

    private fun start(smoke: Boolean) {
        light = smoke
        records.clear()
        round = 0
        runNext()
    }

    private fun runNext() {
        val old = round == 0 || round == 3
        val cls = if (old) OldRun::class.java else NewRun::class.java
        startActivityForResult(Intent(this, cls).putExtra("smoke",light).putExtra("round",round), 7)
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code,result,data)
        if (code != 7) return
        val msg = data?.getStringExtra("result") ?: "Cancelled"
        records.add(msg)
        val report = Build.MODEL + " · API " + Build.VERSION.SDK_INT +
            (if (light) " · smoke" else " · ABBA") + "\n" + records.joinToString("\n")
        output.text = report
        store.edit().putString("last",report).apply()
        round++
        if (result == RESULT_OK && round < (if (light) 2 else 4)) runNext()
    }
}

class OldRun : Run()
class NewRun : Run()

open class Run : Activity() {
    private val old get() = this is OldRun
    private val tag get() = if (old) "A" else "B"
    private lateinit var label: TextView
    private var runner: Thread? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        label = TextView(this).apply {
            setPadding(40,180,40,40)
            textSize = 22f
            text = "KivLab · " + this@Run.tag + " · loading"
        }
        setContentView(label)
        val ime = if (old) null else KivBoardIme()
        runner = kotlin.concurrent.thread {
            val result = runCatching { measure(ime) }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    val text = result.getOrElse { it.toString() }
                    setResult(if (result.isSuccess) RESULT_OK else RESULT_CANCELED, Intent().putExtra("result",text))
                    finish()
                }
            }
        }
    }

    override fun onDestroy() { runner?.interrupt(); super.onDestroy() }

    private fun measure(ime: KivBoardIme?): String {
        val count = if (intent.getBooleanExtra("smoke",false)) 2048 else 131072
        val index = intent.getIntExtra("round",0)
        val base = if (old) BaseEngine() else null
        System.loadLibrary(if (old) "kb_base" else "kivboard_android")
        val seed = assets.open("vi.txt").bufferedReader().use { it.readText() }
        val counts = assets.open("vi.counts").bufferedReader().use { it.readText() }
        if (base != null) {
            base.loadVietnamese(seed)
            base.expandDictionary(null,null)
            base.expandDictionary(seed,counts)
        } else {
            ime!!.loadVietnamese(seed)
            ime.expandDictionary(null,null,null)
            ime.expandDictionary(seed, counts, assets.open("vi.kvt").use { it.readBytes() })
        }
        val prompts = contexts.map { (c,w) ->
            val text = if (old) c.split(" ").takeLast(2).joinToString(" ") else c
            text to Array(3) { w.take(it+1) }
        }
        fun infer(s: String, vi: Boolean, prediction: Boolean, aux: String): String {
            return if (base != null) base.complete(s,vi,prediction,aux).orEmpty()
                else ime!!.complete(s,vi,prediction,aux).orEmpty()
        }
        check("chào" in infer("xin",true,true,""))
        check("you" in infer("thank",false,true,""))
        val next = IntArray(count)
        val key = IntArray(count * 3)
        var seen = 0
        fun step(i: Int) {
            val n = i and 31
            val (ctx, prefixes) = prompts[n]
            val vi = n < 16
            val t = System.nanoTime()
            val predicted = infer(ctx, vi, true, ctx)
            next[i] = (System.nanoTime() - t).toInt()
            seen += predicted.length
            for (j in 0..2) {
                val start = System.nanoTime()
                val out = infer(prefixes[j],vi,false,if (old) ctx else predicted)
                key[3*i+j] = (System.nanoTime() - start).toInt()
                seen += out.length
            }
        }
        repeat(2048) { step(it) }
        System.gc()
        Thread.sleep(800)
        val battery = getSystemService(BatteryManager::class.java)
        val pss = Debug.getPss()
        val native = Debug.getNativeHeapAllocatedSize()
        fun power() = battery.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
        fun charge() = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val charging = battery.isCharging
        val e0 = power()
        val q0 = charge()
        val begin = SystemClock.elapsedRealtime()
        val cpu = Debug.threadCpuTimeNanos()
        for (i in next.indices) {
            if (i % 8192 == 0) {
                if (Thread.interrupted()) throw InterruptedException()
                runOnUiThread { label.text = "KivLab · " + tag + " · round " + (index+1) + "\n" + (100*i/count) + "%" }
            }
            step(i)
        }
        val cost = (Debug.threadCpuTimeNanos() - cpu) / 1000000.0
        val elapsed = SystemClock.elapsedRealtime() - begin
        val e1 = power()
        val q1 = charge()
        val status = if (charging || battery.isCharging) "charging" else "unplugged"
        val energy = if (e0 > 0 && e1 > 0) (e0-e1).toString() else "NA"
        val delta = if (q0 > 0 && q1 > 0) (q0-q1).toString() else "NA"
        fun stats(a: IntArray): String {
            a.sort()
            return fmt(a[a.size/2]/1000.0) + "/" + fmt(a[a.size*95/100]/1000.0)
        }
        check(seen > 0)
        return "$tag · PSS ${fmt(pss/1024.0)} · heap ${fmt(native/1048576.0)} MiB\n" +
            "next ${stats(next)} · key ${stats(key)} µs\n" +
            "CPU ${fmt(cost)} ms · wall $elapsed ms\n$status · Δ$delta µAh · Δ$energy nWh"
    }
}
