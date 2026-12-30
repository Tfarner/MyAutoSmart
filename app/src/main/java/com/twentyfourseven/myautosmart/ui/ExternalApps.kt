package com.twentyfourseven.myautosmart.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Quick links to companion locksmith apps. Package names verified 2026-12-29
 * against Google Play listings: Xhorse = com.xhorse.assembly,
 * MyAutoSmart (Michael Hyde) = com.myautosmart.app.
 * Launches the installed app; falls back to its Play Store page.
 */
object ExternalApps {
    const val XHORSE_PACKAGE = "com.xhorse.assembly"
    const val MYAUTOSMART_PACKAGE = "com.myautosmart.app"

    fun playStoreUrl(pkg: String) = "https://play.google.com/store/apps/details?id=$pkg"

    /** @return true if the app itself launched, false if we fell back to Play Store. */
    fun launch(context: Context, pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onSuccess { return true }
        }
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(store)
        } catch (_: ActivityNotFoundException) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(playStoreUrl(pkg)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        return false
    }
}
