package com.kbk.launcher.rules

import java.text.Normalizer

/** What the launcher shows next to an app (L-08, L-09). */
sealed interface LauncherStatus {
    data object Open : LauncherStatus

    /** Locked by the challenge: tapping starts the 30-second breathing. */
    data object Locked : LauncherStatus

    /** Blocked by a focus session, schedule or used-up limit: tapping shows the block screen. */
    data class Blocked(val reason: BlockReason, val label: String) : LauncherStatus

    /** A challenge app unlocked for [minutesLeft] more minutes (at least 1). */
    data class Unlocked(val minutesLeft: Long) : LauncherStatus
}

/** Pure rules for KBK Launcher (L-01..L-14): sorting, sections, search, alphabet strip, favourites. */
object LauncherRules {
    const val MAX_FAVOURITES = 6
    const val OTHER_SECTION = '#'
    val LETTERS: List<Char> = ('A'..'Z').toList() + OTHER_SECTION

    /** Lower case without accents, so "Éxpress" sorts and matches like "express". */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()

    /** A–Z by the first letter; digits, symbols and other scripts go to "#". */
    fun sectionOf(label: String): Char {
        val c = normalize(label).firstOrNull()?.uppercaseChar() ?: return OTHER_SECTION
        return if (c in 'A'..'Z') c else OTHER_SECTION
    }

    fun <T> sorted(items: List<T>, label: (T) -> String): List<T> =
        items.sortedWith(compareBy<T>({ sectionOf(label(it)) == OTHER_SECTION }, { normalize(label(it)) }))

    /** Items grouped under their letter, letters in A–Z order with "#" last. */
    fun <T> sections(items: List<T>, label: (T) -> String): List<Pair<Char, List<T>>> =
        sorted(items, label).groupBy { sectionOf(label(it)) }.toList()

    /**
     * Search (L-07): names starting with the query first, then a word starting with it, then containing it;
     * alphabetical within each group. A blank query matches nothing.
     */
    fun <T> search(items: List<T>, query: String, label: (T) -> String): List<T> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        return items.mapNotNull { item ->
            val name = normalize(label(item))
            val rank = when {
                name.startsWith(q) -> 0
                name.split(' ', '-', '.', '_').any { it.startsWith(q) } -> 1
                name.contains(q) -> 2
                else -> return@mapNotNull null
            }
            Triple(rank, name, item)
        }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
    }

    /** Which letter of the strip is under a touch at [y] in a strip [height] tall (L-06). */
    fun letterIndexAt(y: Float, height: Float, count: Int = LETTERS.size): Int {
        if (height <= 0f || count <= 0) return 0
        return (y / height * count).toInt().coerceIn(0, count - 1)
    }

    /** Letters near the thumb grow (up to 3 letters away): 1 is normal size. */
    fun waveScale(index: Int, active: Int?): Float {
        if (active == null) return 1f
        val pull = (3 - kotlin.math.abs(index - active)).coerceAtLeast(0)
        return 1f + pull * 0.35f
    }

    /** How far (in units of the letter size) a letter moves left towards the thumb. */
    fun waveShift(index: Int, active: Int?): Float {
        if (active == null) return 0f
        return (3 - kotlin.math.abs(index - active)).coerceAtLeast(0) * 0.9f
    }

    /**
     * Favourites (L-04): the saved list if the user made one (apps no longer installed dropped), else the
     * installed defaults; never more than [MAX_FAVOURITES].
     */
    fun favourites(saved: List<String>?, installed: Set<String>, defaults: List<String>): List<String> =
        (saved ?: defaults).filter { it in installed }.distinct().take(MAX_FAVOURITES)

    fun addFavourite(list: List<String>, pkg: String): List<String> =
        if (pkg in list || list.size >= MAX_FAVOURITES) list else list + pkg

    fun removeFavourite(list: List<String>, pkg: String): List<String> = list - pkg

    fun moveFavourite(list: List<String>, pkg: String, by: Int): List<String> {
        val i = list.indexOf(pkg)
        if (i < 0) return list
        val j = (i + by).coerceIn(0, list.size - 1)
        if (i == j) return list
        return list.toMutableList().apply { add(j, removeAt(i)) }
    }

    /** A locked app or anything during strict mode cannot be uninstalled from the launcher (L-10). */
    fun canUninstall(status: LauncherStatus, strictRunning: Boolean): Boolean =
        !strictRunning && status !is LauncherStatus.Locked && status !is LauncherStatus.Blocked

    /** The launcher's view of [decision] for one app, with unlock time left for challenge apps. */
    fun statusOf(
        packageName: String,
        decision: Decision,
        challenge: Set<String>,
        unlockedUntilMs: Map<String, Long>,
        nowMs: Long,
    ): LauncherStatus = when (decision) {
        is Decision.Block -> if (decision.reason == BlockReason.CHALLENGE) {
            LauncherStatus.Locked
        } else {
            LauncherStatus.Blocked(
                decision.reason,
                when (decision.reason) {
                    BlockReason.FOCUS -> "Focus"
                    BlockReason.SCHEDULE -> decision.ruleName
                    BlockReason.LIMIT -> "Limit reached"
                    else -> "Blocked"
                },
            )
        }
        else -> {
            val until = unlockedUntilMs[packageName]
            if (packageName in challenge && until != null && until > nowMs) {
                LauncherStatus.Unlocked(((until - nowMs + 59_999) / 60_000).coerceAtLeast(1))
            } else {
                LauncherStatus.Open
            }
        }
    }
}
