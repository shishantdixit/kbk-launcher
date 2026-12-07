package com.kbk.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf

@Suppress("DEPRECATION") // the simple Robolectric shadow APIs are enough for tests
object TestSetup {
    val context: Context get() = ApplicationProvider.getApplicationContext()

    /** package to (label, ApplicationInfo.category). */
    val apps = linkedMapOf(
        "com.whatsapp" to ("WhatsApp" to -1),
        "org.telegram.messenger" to ("Telegram" to -1),
        "com.instagram.android" to ("Instagram" to -1),
        "com.facebook.katana" to ("Facebook" to -1),
        "com.google.android.youtube" to ("YouTube" to -1),
        "com.netflix.mediaclient" to ("Netflix" to -1),
        "com.spotify.music" to ("Spotify" to -1),
        "com.phonepe.app" to ("PhonePe" to -1),
        "com.google.android.apps.nbu.paisa.user" to ("Google Pay" to -1),
        "com.amazon.mShop.android.shopping" to ("Amazon" to -1),
        "in.swiggy.android" to ("Swiggy" to -1),
        "com.android.chrome" to ("Chrome" to -1),
        "com.google.android.apps.maps" to ("Maps" to -1),
        "com.android.camera" to ("Camera" to -1),
        "com.supercell.clashofclans" to ("Clash of Clans" to 0),
        "com.example.notes" to ("Notes" to 7),
    )
    const val LAUNCHER = "com.android.launcher3"

    fun installApps() {
        val pm = shadowOf(context.packageManager)
        apps.forEach { (pkg, value) ->
            val (label, category) = value
            val info = ApplicationInfo().apply {
                packageName = pkg
                name = label
                nonLocalizedLabel = label
                this.category = category
            }
            pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = info })
            val resolve = ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main"; applicationInfo = info }
                nonLocalizedLabel = label
            }
            pm.addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), resolve)
            pm.addActivityIfNotPresent(ComponentName(pkg, "$pkg.Main"))
        }
        val home = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = LAUNCHER; name = "$LAUNCHER.Home" } }
        pm.addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), home)
    }
}
