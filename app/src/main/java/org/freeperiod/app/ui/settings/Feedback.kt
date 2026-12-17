package org.freeperiod.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.Locale

/** Technical lines only; never cycle data, entries or notes. The user sees and can edit them in the mail app. */
internal fun feedbackInfo(version: String, sdk: Int, device: String, locale: Locale): String =
    "FreePeriod $version · Android API $sdk · $device · ${locale.toLanguageTag()}"

/** Hands a prepared email to the user's mail app; FreePeriod itself sends nothing and needs no internet. */
class AndroidFeedbackMail(private val context: Context) : FeedbackMail {
    override fun open(subject: String, includeInfo: Boolean): Boolean {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
        val body = if (includeInfo) "\n\n—\n" + feedbackInfo(version, Build.VERSION.SDK_INT, "${Build.MANUFACTURER} ${Build.MODEL}", Locale.getDefault()) else ""
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return try { context.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
    }
}
