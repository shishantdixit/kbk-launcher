package com.kbk.launcher.rules

/** Folders of the grid style (L-16): each app lands in one; the user can move an app to another. */
enum class AppCategory(val title: String) {
    CHAT("Chat"),
    SOCIAL("Social"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    PHOTOS("Photos"),
    GAMES("Games"),
    SHOPPING("Shopping"),
    FOOD("Food"),
    MONEY("Money"),
    TRAVEL("Travel"),
    NEWS("News"),
    WORK("Work"),
    INTERNET("Internet"),
    TOOLS("Tools"),
    OTHER("Other"),
}

/** Sorting apps into folders from what Android says about them and a list of well-known apps (L-16). */
object AppCategories {
    // ApplicationInfo.category values (API 26+), passed as plain ints so the rules stay free of Android.
    const val CATEGORY_UNDEFINED = -1
    const val CATEGORY_GAME = 0
    const val CATEGORY_AUDIO = 1
    const val CATEGORY_VIDEO = 2
    const val CATEGORY_IMAGE = 3
    const val CATEGORY_SOCIAL = 4
    const val CATEGORY_NEWS = 5
    const val CATEGORY_MAPS = 6
    const val CATEGORY_PRODUCTIVITY = 7
    const val CATEGORY_ACCESSIBILITY = 8

    private val known: Map<String, AppCategory> = mapOf(
        "com.whatsapp" to AppCategory.CHAT,
        "com.whatsapp.w4b" to AppCategory.CHAT,
        "org.telegram.messenger" to AppCategory.CHAT,
        "com.facebook.orca" to AppCategory.CHAT,
        "com.google.android.apps.messaging" to AppCategory.CHAT,
        "com.samsung.android.messaging" to AppCategory.CHAT,
        "com.discord" to AppCategory.CHAT,
        "com.google.android.dialer" to AppCategory.CHAT,
        "com.samsung.android.dialer" to AppCategory.CHAT,
        "com.instagram.android" to AppCategory.SOCIAL,
        "com.facebook.katana" to AppCategory.SOCIAL,
        "com.facebook.lite" to AppCategory.SOCIAL,
        "com.snapchat.android" to AppCategory.SOCIAL,
        "com.twitter.android" to AppCategory.SOCIAL,
        "com.linkedin.android" to AppCategory.SOCIAL,
        "com.pinterest" to AppCategory.SOCIAL,
        "in.mohalla.sharechat" to AppCategory.SOCIAL,
        "com.reddit.frontpage" to AppCategory.SOCIAL,
        "com.google.android.youtube" to AppCategory.VIDEOS,
        "com.netflix.mediaclient" to AppCategory.VIDEOS,
        "in.startv.hotstar" to AppCategory.VIDEOS,
        "com.amazon.avod.thirdpartyclient" to AppCategory.VIDEOS,
        "com.mxtech.videoplayer.ad" to AppCategory.VIDEOS,
        "com.spotify.music" to AppCategory.MUSIC,
        "com.jio.media.jiobeats" to AppCategory.MUSIC,
        "com.gaana" to AppCategory.MUSIC,
        "com.google.android.apps.youtube.music" to AppCategory.MUSIC,
        "com.google.android.apps.photos" to AppCategory.PHOTOS,
        "com.sec.android.gallery3d" to AppCategory.PHOTOS,
        "com.sec.android.app.camera" to AppCategory.PHOTOS,
        "com.android.camera" to AppCategory.PHOTOS,
        "com.amazon.mShop.android.shopping" to AppCategory.SHOPPING,
        "com.flipkart.android" to AppCategory.SHOPPING,
        "com.myntra.android" to AppCategory.SHOPPING,
        "com.meesho.supply" to AppCategory.SHOPPING,
        "com.android.vending" to AppCategory.SHOPPING,
        "in.swiggy.android" to AppCategory.FOOD,
        "com.application.zomato" to AppCategory.FOOD,
        "com.grofers.customerapp" to AppCategory.FOOD,
        "com.zeptoconsumerapp" to AppCategory.FOOD,
        "net.one97.paytm" to AppCategory.MONEY,
        "com.phonepe.app" to AppCategory.MONEY,
        "com.google.android.apps.nbu.paisa.user" to AppCategory.MONEY,
        "in.org.npci.upiapp" to AppCategory.MONEY,
        "com.samsung.android.spay" to AppCategory.MONEY,
        "com.ubercab" to AppCategory.TRAVEL,
        "com.olacabs.customer" to AppCategory.TRAVEL,
        "com.rapido.passenger" to AppCategory.TRAVEL,
        "cris.org.in.prs.ima" to AppCategory.TRAVEL,
        "com.google.android.apps.maps" to AppCategory.TRAVEL,
        "com.makemytrip" to AppCategory.TRAVEL,
        "com.nis.app" to AppCategory.NEWS,
        "com.google.android.apps.magazines" to AppCategory.NEWS,
        "com.android.chrome" to AppCategory.INTERNET,
        "com.sec.android.app.sbrowser" to AppCategory.INTERNET,
        "org.mozilla.firefox" to AppCategory.INTERNET,
        "com.brave.browser" to AppCategory.INTERNET,
        "com.google.android.googlequicksearchbox" to AppCategory.INTERNET,
        "com.google.android.gm" to AppCategory.WORK,
        "com.microsoft.office.outlook" to AppCategory.WORK,
        "com.google.android.apps.docs" to AppCategory.WORK,
        "com.microsoft.teams" to AppCategory.WORK,
        "com.Slack" to AppCategory.WORK,
        "com.google.android.calendar" to AppCategory.WORK,
        "com.samsung.android.calendar" to AppCategory.WORK,
    )

    /** Parts of package names, checked in order after the known list. */
    private val keywords: List<Pair<String, AppCategory>> = listOf(
        "bank" to AppCategory.MONEY,
        "upi" to AppCategory.MONEY,
        "wallet" to AppCategory.MONEY,
        "payment" to AppCategory.MONEY,
        "messenger" to AppCategory.CHAT,
        "chat" to AppCategory.CHAT,
        "game" to AppCategory.GAMES,
        "music" to AppCategory.MUSIC,
        "radio" to AppCategory.MUSIC,
        "video" to AppCategory.VIDEOS,
        "movie" to AppCategory.VIDEOS,
        "camera" to AppCategory.PHOTOS,
        "gallery" to AppCategory.PHOTOS,
        "photo" to AppCategory.PHOTOS,
        "shop" to AppCategory.SHOPPING,
        "food" to AppCategory.FOOD,
        "grocery" to AppCategory.FOOD,
        "travel" to AppCategory.TRAVEL,
        "maps" to AppCategory.TRAVEL,
        "cab" to AppCategory.TRAVEL,
        "rail" to AppCategory.TRAVEL,
        "flight" to AppCategory.TRAVEL,
        "news" to AppCategory.NEWS,
        "browser" to AppCategory.INTERNET,
        "office" to AppCategory.WORK,
        "mail" to AppCategory.WORK,
    )

    /**
     * The folder for an app: the user's choice first, then well-known apps, then words in the package name,
     * then the category the app declares, then Tools for system apps, else Other.
     */
    fun categorize(packageName: String, systemCategory: Int, isSystemApp: Boolean, override: AppCategory? = null): AppCategory {
        override?.let { return it }
        known[packageName]?.let { return it }
        val name = packageName.lowercase()
        keywords.firstOrNull { (word, _) -> name.contains(word) }?.let { return it.second }
        when (systemCategory) {
            CATEGORY_GAME -> return AppCategory.GAMES
            CATEGORY_AUDIO -> return AppCategory.MUSIC
            CATEGORY_VIDEO -> return AppCategory.VIDEOS
            CATEGORY_IMAGE -> return AppCategory.PHOTOS
            CATEGORY_SOCIAL -> return AppCategory.SOCIAL
            CATEGORY_NEWS -> return AppCategory.NEWS
            CATEGORY_MAPS -> return AppCategory.TRAVEL
            CATEGORY_PRODUCTIVITY -> return AppCategory.WORK
            CATEGORY_ACCESSIBILITY -> return AppCategory.TOOLS
        }
        return if (isSystemApp) AppCategory.TOOLS else AppCategory.OTHER
    }

    /** Folders in a fixed order with their apps A–Z; empty folders are left out and Other comes last. */
    fun <T> folders(items: List<T>, category: (T) -> AppCategory, label: (T) -> String): List<Pair<AppCategory, List<T>>> =
        items.groupBy(category).toList()
            .sortedBy { it.first.ordinal }
            .map { (c, apps) -> c to LauncherRules.sorted(apps, label) }

    /** Stored overrides look like "package=CATEGORY"; unknown names are ignored. */
    fun parseOverrides(entries: Set<String>): Map<String, AppCategory> = entries.mapNotNull { entry ->
        val parts = entry.split('=', limit = 2)
        if (parts.size != 2) return@mapNotNull null
        val c = AppCategory.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNull null
        parts[0] to c
    }.toMap()

    fun withOverride(entries: Set<String>, packageName: String, category: AppCategory?): Set<String> {
        val rest = entries.filterNot { it.startsWith("$packageName=") }.toSet()
        return if (category == null) rest else rest + "$packageName=${category.name}"
    }
}
