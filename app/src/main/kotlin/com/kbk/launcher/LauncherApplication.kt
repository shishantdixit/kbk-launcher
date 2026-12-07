package com.kbk.launcher

import android.app.Application
import android.content.Context
import com.kbk.launcher.data.AppCatalog
import com.kbk.launcher.data.LockDatabase
import com.kbk.launcher.data.LockRepository
import com.kbk.launcher.data.SettingsStore
import com.kbk.launcher.data.UsageReader
import java.time.Clock

/** Hand-made dependency container; small enough that a DI framework would cost more than it saves. */
class AppContainer(context: Context) {
    val clock: Clock = Clock.systemDefaultZone()
    val settings = SettingsStore(context)
    val database = LockDatabase.create(context)
    val dao = database.dao()
    val catalog = AppCatalog(context)
    val usage = UsageReader(context) { catalog.homePackages() + context.packageName }
    val locks = LockRepository(dao, settings, catalog, clock)
}

class LauncherApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as LauncherApplication).container
