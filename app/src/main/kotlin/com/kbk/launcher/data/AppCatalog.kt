package com.kbk.launcher.data

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.kbk.launcher.rules.AppCategories
import com.kbk.launcher.rules.Challenge
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.ConcurrentHashMap

/** One launchable activity, in the main profile or another one (work, Dual Messenger, Secure Folder) (L-05). */
data class LauncherApp(
    val packageName: String,
    val component: ComponentName,
    val label: String,
    val user: UserHandle,
    val work: Boolean,
    /** ApplicationInfo.category, or -1 (L-16). */
    val systemCategory: Int,
    val isSystem: Boolean,
) {
    val key: String get() = "${component.flattenToShortString()}#${user.hashCode()}"
}

/** Installed apps: listing, names, icons, launching, uninstalling, default favourites (L-01, L-04, L-05). */
class AppCatalog(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val pm = context.packageManager
    private val labels = ConcurrentHashMap<String, String>()

    private fun ApplicationInfo.category(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) category else -1
    private fun ApplicationInfo.system(): Boolean = flags and ApplicationInfo.FLAG_SYSTEM != 0

    fun apps(): List<LauncherApp> {
        val me = Process.myUserHandle()
        val profiles = runCatching { launcherApps.profiles }.getOrDefault(listOf(me))
        val fromLauncherApps = profiles.flatMap { user ->
            runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList()).map {
                val label = if (user == me) it.label.toString() else pm.getUserBadgedLabel(it.label, user).toString()
                val info = it.applicationInfo
                LauncherApp(info.packageName, it.componentName, label, user, user != me, info.category(), info.system())
            }
        }
        val list = fromLauncherApps.ifEmpty {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map {
                val info = it.activityInfo
                LauncherApp(
                    info.packageName, ComponentName(info.packageName, info.name), it.loadLabel(pm).toString(), me, false,
                    info.applicationInfo?.category() ?: -1, info.applicationInfo?.system() ?: false,
                )
            }
        }
        return list.filter { it.packageName != context.packageName }.distinctBy { it.key }
    }

    fun changes(): Flow<Unit> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageAdded(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) { trySend(Unit) }
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) { trySend(Unit) }
        }
        launcherApps.registerCallback(callback)
        awaitClose { launcherApps.unregisterCallback(callback) }
    }

    fun label(packageName: String): String = labels.getOrPut(packageName) {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            Challenge.DEFAULT_APPS[packageName] ?: packageName
        }
    }

    fun isInstalled(packageName: String): Boolean = try {
        pm.getApplicationInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Icons as ready-to-draw bitmaps, kept in memory so scrolling never reloads them (smoothness). */
    private val iconCache = object : android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: androidx.compose.ui.graphics.ImageBitmap) = value.width * value.height * 4
    }

    fun cachedIcon(packageName: String): androidx.compose.ui.graphics.ImageBitmap? = iconCache.get(packageName)

    /** Loads (or returns the cached) icon bitmap; call off the main thread. */
    fun iconBitmap(packageName: String): androidx.compose.ui.graphics.ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        val bitmap = icon(packageName)?.toBitmap(ICON_PX, ICON_PX) ?: return null
        bitmap.prepareToDraw()
        return bitmap.asImageBitmap().also { iconCache.put(packageName, it) }
    }

    /** Fills the cache for these apps ahead of time, so Home and the drawer show icons at once. */
    fun warmIcons(packages: Collection<String>) = packages.forEach { if (iconCache.get(it) == null) iconBitmap(it) }

    fun icon(packageName: String): Drawable? = try {
        pm.getApplicationIcon(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    companion object {
        const val ICON_PX = 128
    }

    fun homePackages(): Set<String> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet()

    /** Opens the app in its own profile; a paused work profile is asked to turn on, never swapped for the personal copy. */
    fun launch(app: LauncherApp, bounds: Rect? = null) {
        if (app.work && runCatching { users.isQuietModeEnabled(app.user) }.getOrDefault(false)) {
            val asked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && runCatching { users.requestQuietModeEnabled(false, app.user) }.getOrDefault(false)
            if (!asked) Toast.makeText(context, "Work apps are paused. Turn them on first.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            if (app.work) {
                launcherApps.startMainActivity(app.component, app.user, bounds, null)
            } else {
                context.startActivity(
                    Intent.makeMainActivity(app.component)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                        .also { it.sourceBounds = bounds },
                )
            }
        } catch (_: Exception) {
            if (app.work) {
                Toast.makeText(context, "Could not open ${app.label}", Toast.LENGTH_SHORT).show()
                return
            }
            pm.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    fun openAppInfo(app: LauncherApp) {
        try {
            launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun uninstall(app: LauncherApp) {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Phone, Messages, Camera, WhatsApp, browser, Maps: the ones installed (L-04). */
    fun defaultFavourites(): List<String> {
        fun resolve(intent: Intent): String? =
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }
        val dialer = runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val camera = resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        val browser = resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
        return listOfNotNull(dialer, sms, camera, "com.whatsapp", browser, "com.google.android.apps.maps").distinct()
    }

    fun category(app: LauncherApp, overrides: Map<String, com.kbk.launcher.rules.AppCategory>) =
        AppCategories.categorize(app.packageName, app.systemCategory, app.isSystem, overrides[app.packageName])

    @Suppress("DEPRECATION") // the replacement needs a newer API level than minSdk
    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply { data = Uri.fromParts("package", context.packageName, null) }
}
