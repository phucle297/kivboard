package com.kivboard.android

import android.app.KeyguardManager
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import org.json.JSONArray

internal const val CLIP_PREFS = "clipboard"
internal const val CLIP_LIFETIME = 60 * 60 * 1000L
internal const val PASTE_WINDOW = 3 * 60 * 1000L

/** Offer a copied text once, for a few minutes. Reads only when and what kind, never the text. */
internal fun offersPaste(copiedAt: Long, usedAt: Long, now: Long, isText: Boolean) =
    isText && copiedAt > usedAt && now - copiedAt in 0..PASTE_WINDOW

internal data class Clip(val text: String, val time: Long, val pinned: Boolean = false)

internal fun recentClips(clips: List<Clip>, now: Long) = clips.asSequence()
    .filter {
        (it.pinned || it.time > now - CLIP_LIFETIME) && it.time <= now &&
            it.text.length <= 4096 && it.text.isNotBlank()
    }
    .sortedByDescending { it.pinned }.distinctBy { it.text }.take(20).toList()

internal class ClipboardHistory(context: Context, private val privateEditor: () -> Boolean, private val refresh: () -> Unit) {
    private val prefs = context.getSharedPreferences(CLIP_PREFS, Context.MODE_PRIVATE)
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private val lock = context.getSystemService(KeyguardManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val expire = Runnable { prune() }
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { capture() }
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if ((key == "enabled" || key == null) && !enabled) {
            stopListening()
            items = emptyList()
            refresh()
        }
    }
    val enabled get() = prefs.getBoolean("enabled", false)
    val unlocked get() = !lock.isDeviceLocked
    var items = emptyList<Clip>()
        private set

    init {
        prefs.registerOnSharedPreferenceChangeListener(settingsListener)
        if (enabled) {
            val saved = JSONArray(prefs.getString("items", "[]")!!)
            items = List(saved.length()) { i ->
                val pair = saved.getJSONArray(i)
                Clip(pair.getString(0), pair.getLong(1), pair.optBoolean(2))
            }
            prune()
            manager.addPrimaryClipChangedListener(listener)
        }
    }

    fun stop() {
        prefs.unregisterOnSharedPreferenceChangeListener(settingsListener)
        stopListening()
    }

    private fun stopListening() {
        manager.removePrimaryClipChangedListener(listener)
        handler.removeCallbacks(expire)
    }

    fun enable(active: Boolean) {
        prefs.edit().clear().putBoolean("enabled", active).apply()
        if (active) {
            manager.addPrimaryClipChangedListener(listener)
            capture()
            refresh()
        }
    }

    fun pin(clip: Clip) {
        val updated = clip.copy(pinned = !clip.pinned, time = System.currentTimeMillis())
        save(listOf(updated) + (items - clip))
    }

    fun remove(clip: Clip?) = save(if (clip == null) emptyList() else items - clip)

    private fun primaryClip() = try { manager.primaryClip } catch (_: SecurityException) { null }

    // Direct paste is an explicit action. Never send its contents through history or previews.
    fun currentText(): String? {
        if (!unlocked) return null
        val data = primaryClip() ?: return null
        return if (data.itemCount > 0) data.getItemAt(0).text?.toString()?.takeIf { it.isNotEmpty() } else null
    }

    /** When the current text was copied, or null. Asks for the description only, not the contents. */
    fun copiedTextTime(): Long? {
        if (!unlocked) return null
        val description = try { manager.primaryClipDescription } catch (_: SecurityException) { null } ?: return null
        return description.timestamp.takeIf {
            description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
        }
    }

    fun capture() {
        if (!enabled || !unlocked) return
        prune()
        if (privateEditor()) {
            // Skip this copy even after switching back to a normal editor.
            prefs.edit().putLong("last", System.currentTimeMillis()).apply()
            return
        }
        val data = primaryClip() ?: return
        val description = data.description
        if (description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true || data.itemCount == 0) return
        val text = data.getItemAt(0).text ?: return
        if (text.length > 4096 || text.isBlank()) return
        // Keep the watermark after deletion so reopening the panel won't restore a removed item.
        val time = description.timestamp
        if (time <= prefs.getLong("last", 0L)) return
        save(listOf(Clip(text.toString(), time)) + items, time)
    }

    private fun prune() = save(items)

    private fun save(clips: List<Clip>, timestamp: Long? = null) {
        val now = System.currentTimeMillis()
        val next = recentClips(clips, now)
        handler.removeCallbacks(expire)
        next.lastOrNull { !it.pinned }?.let { handler.postDelayed(expire, it.time + CLIP_LIFETIME - now) }
        if (next == items && timestamp == null) return
        items = next
        val json = JSONArray()
        for (clip in next) json.put(JSONArray().put(clip.text).put(clip.time).put(clip.pinned))
        val editor = prefs.edit().putString("items", json.toString())
        if (timestamp != null) editor.putLong("last", timestamp)
        editor.apply()
        refresh()
    }
}
