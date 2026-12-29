package com.kivboard.android

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.autofill.AutofillManager

internal class PasswordManager(val name: String, val launch: Intent?)

/** The autofill service chosen in Android settings, such as 1Password. */
@android.annotation.TargetApi(28)
internal fun Context.passwordManager(): PasswordManager? {
    val service = try {
        getSystemService(AutofillManager::class.java)?.autofillServiceComponentName
    } catch (_: RuntimeException) {
        // The system reports a slow answer this way.
        null
    } ?: return null
    // Google's service lives in Play services, whose name and app would only confuse.
    if (service.packageName == "com.google.android.gms") return PasswordManager("Google", null)
    return try {
        val app = packageManager.getApplicationInfo(service.packageName, 0)
        PasswordManager(packageManager.getApplicationLabel(app).toString(), packageManager.getLaunchIntentForPackage(service.packageName))
    } catch (_: PackageManager.NameNotFoundException) { null }
}
