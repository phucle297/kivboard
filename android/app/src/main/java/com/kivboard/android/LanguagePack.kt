package com.kivboard.android

import android.content.Context
import java.io.IOException

internal const val VIETNAMESE_PACK = "vietnamese"
internal const val TYPING_LANGUAGE = "telex"

internal fun Context.vietnameseCorpus(): String? = try {
    applicationContext.assets.open("vi.txt").bufferedReader().use { it.readText() }
} catch (_: IOException) {
    null
}
