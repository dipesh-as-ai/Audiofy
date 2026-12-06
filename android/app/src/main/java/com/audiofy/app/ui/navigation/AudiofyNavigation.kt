package com.audiofy.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import java.net.URLDecoder
import java.net.URLEncoder

enum class BottomTab(val label: String, val rootRoute: String) {
    HOME("Home", NavRoutes.HOME_ROOT),
    EXPLORE("Explore", NavRoutes.EXPLORE_ROOT),
    SEARCH("Search", NavRoutes.SEARCH_ROOT),
    LIBRARY("Library", NavRoutes.LIBRARY_ROOT)
}

object NavRoutes {
    const val HOME_ROOT = "home_root"
    const val EXPLORE_ROOT = "explore_root"
    const val SEARCH_ROOT = "search_root"
    const val LIBRARY_ROOT = "library_root"

    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val COLLECTION_DETAIL = "collection/{type}/{value}/{label}"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"

    fun playlist(id: String) = "playlist/${encode(id)}"
    fun collection(type: String, value: String, label: String = value) =
        "collection/${encode(type)}/${encode(value)}/${encode(label)}"

    fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")
    fun decode(v: String?): String =
        v?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()
}

@Immutable
sealed interface AppDestination {
    val saveKey: String

    @Immutable
    data class TabRoot(val tab: BottomTab) : AppDestination {
        override val saveKey: String = "root_${tab.name}"
    }

    @Immutable
    data class PlaylistDetail(val playlistId: String) : AppDestination {
        override val saveKey: String = "playlist_${playlistId.hashCode()}"
    }

    @Immutable
    data class CollectionDetail(
        val type: String,
        val value: String,
        val label: String
    ) : AppDestination {
        override val saveKey: String = "col_${type}_${value.hashCode()}"
    }

    /** Explore → "View all" on a recommendation row: endless songs like that row. */
    @Immutable
    data class ExploreRow(val rowId: String, val title: String) : AppDestination {
        override val saveKey: String = "explorerow_${rowId.hashCode()}"
    }

    @Immutable
    data object Downloads : AppDestination {
        override val saveKey: String = "downloads"
    }

    @Immutable
    data object Settings : AppDestination {
        override val saveKey: String = "settings"
    }

    fun toToken(): String = when (this) {
        is TabRoot -> "root|${tab.name}"
        is PlaylistDetail -> "playlist|${NavRoutes.encode(playlistId)}"
        is CollectionDetail -> "collection|${NavRoutes.encode(type)}|${NavRoutes.encode(value)}|${NavRoutes.encode(label)}"
        is ExploreRow -> "explorerow|${NavRoutes.encode(rowId)}|${NavRoutes.encode(title)}"
        Downloads -> "downloads"
        Settings -> "settings"
    }

    companion object {
        fun fromToken(token: String): AppDestination? {
            val parts = token.split('|')
            return when (parts.firstOrNull()) {
                "root" -> parts.getOrNull(1)
                    ?.let { name -> runCatching { BottomTab.valueOf(name) }.getOrNull() }
                    ?.let(::TabRoot)
                "playlist" -> parts.getOrNull(1)?.let { PlaylistDetail(NavRoutes.decode(it)) }
                "collection" -> if (parts.size >= 4) {
                    CollectionDetail(
                        type = NavRoutes.decode(parts[1]),
                        value = NavRoutes.decode(parts[2]),
                        label = NavRoutes.decode(parts[3])
                    )
                } else null
                "explorerow" -> if (parts.size >= 3) ExploreRow(NavRoutes.decode(parts[1]), NavRoutes.decode(parts[2])) else null
                "downloads" -> Downloads
                "settings" -> Settings
                else -> null
            }
        }
    }
}

/**
 * Pure-Kotlin tab history stack so tab selection & back-navigation order
 * can be unit tested cleanly and restored across configuration changes.
 */
class TabHistoryStack(initialTabs: List<BottomTab> = listOf(BottomTab.HOME)) {
    val history: SnapshotStateList<BottomTab> = mutableStateListOf<BottomTab>().apply {
        if (initialTabs.isEmpty()) add(BottomTab.HOME) else addAll(initialTabs)
    }

    val currentTab: BottomTab
        get() = history.lastOrNull() ?: BottomTab.HOME

    val hasPreviousTab: Boolean
        get() = history.size > 1

    fun select(tab: BottomTab) {
        if (currentTab == tab) return
        if (tab == BottomTab.HOME) {
            history.clear()
            history.add(BottomTab.HOME)
            return
        }
        history.remove(tab)
        if (history.isEmpty()) history.add(BottomTab.HOME)
        history.add(tab)
    }

    fun popTab(): BottomTab? {
        if (history.size <= 1) return null
        history.removeAt(history.lastIndex)
        return currentTab
    }
}

/**
 * Pure-Compose multi-tab back stack coordinator replacing NavHost per tab.
 * Eliminates Navigation Compose AnimatedContent/NavGraph lifecycle stalls across
 * rapid tab switches while keeping independent per-tab back stacks & system Back order.
 */
@Stable
class AudiofyNavState(
    val tabStack: TabHistoryStack = TabHistoryStack(),
    initialStacks: Map<BottomTab, List<AppDestination>> = emptyMap()
) {
    private val perTabStacks: Map<BottomTab, SnapshotStateList<AppDestination>> =
        BottomTab.entries.associateWith { tab ->
            mutableStateListOf<AppDestination>().apply {
                val restored = initialStacks[tab].orEmpty()
                if (restored.isEmpty()) add(AppDestination.TabRoot(tab)) else addAll(restored)
            }
        }

    var selectedTab by mutableStateOf(tabStack.currentTab)
        private set

    val currentDestination: AppDestination
        get() = perTabStacks.getValue(selectedTab).lastOrNull() ?: AppDestination.TabRoot(selectedTab)

    val activeTabHasNestedStack: Boolean
        get() = perTabStacks.getValue(selectedTab).size > 1

    fun stackFor(tab: BottomTab): List<AppDestination> = perTabStacks.getValue(tab).toList()

    fun selectTab(tab: BottomTab) {
        if (selectedTab == tab) {
            // Re-tapping active tab pops back to that tab's root screen
            popToRoot(tab)
            return
        }
        tabStack.select(tab)
        selectedTab = tabStack.currentTab
    }

    fun switchToTabAndResetRoot(tab: BottomTab) {
        tabStack.select(tab)
        selectedTab = tabStack.currentTab
        popToRoot(tab)
    }

    fun navigateInActiveTab(destination: AppDestination) {
        val stack = perTabStacks.getValue(selectedTab)
        if (stack.lastOrNull() != destination) {
            stack.add(destination)
        }
    }

    fun popCurrentScreen(): Boolean {
        val stack = perTabStacks.getValue(selectedTab)
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    private fun popToRoot(tab: BottomTab) {
        val stack = perTabStacks.getValue(tab)
        while (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        }
        if (stack.isEmpty()) {
            stack.add(AppDestination.TabRoot(tab))
        }
    }

    fun shouldInterceptSystemBack(): Boolean =
        activeTabHasNestedStack || tabStack.hasPreviousTab

    fun handleSystemBack(): Boolean {
        if (popCurrentScreen()) return true

        val prevTab = tabStack.popTab()
        if (prevTab != null) {
            selectedTab = prevTab
            return true
        }
        return false
    }

    fun serializeState(): List<String> = buildList {
        add("tabs:" + tabStack.history.joinToString(",") { it.name })
        BottomTab.entries.forEach { tab ->
            val tokens = perTabStacks.getValue(tab).joinToString(";") { it.toToken() }
            add("stack:${tab.name}:$tokens")
        }
    }

    companion object {
        fun restoreFromState(saved: List<String>): AudiofyNavState {
            var restoredTabs: List<BottomTab> = listOf(BottomTab.HOME)
            val stacks = mutableMapOf<BottomTab, List<AppDestination>>()
            for (line in saved) {
                when {
                    line.startsWith("tabs:") -> {
                        val parsed = line.removePrefix("tabs:")
                            .split(',')
                            .mapNotNull { name -> runCatching { BottomTab.valueOf(name) }.getOrNull() }
                        if (parsed.isNotEmpty()) restoredTabs = parsed
                    }
                    line.startsWith("stack:") -> {
                        val rest = line.removePrefix("stack:")
                        val sep = rest.indexOf(':')
                        if (sep > 0) {
                            val tab = runCatching { BottomTab.valueOf(rest.substring(0, sep)) }.getOrNull()
                            val entries = rest.substring(sep + 1)
                                .split(';')
                                .mapNotNull { AppDestination.fromToken(it) }
                            if (tab != null && entries.isNotEmpty()) {
                                stacks[tab] = entries
                            }
                        }
                    }
                }
            }
            return AudiofyNavState(
                tabStack = TabHistoryStack(restoredTabs),
                initialStacks = stacks
            )
        }
    }
}

@Composable
fun rememberAudiofyNavState(): AudiofyNavState {
    return rememberSaveable(
        saver = Saver(
            save = { it.serializeState() },
            restore = { saved -> AudiofyNavState.restoreFromState(saved) }
        )
    ) {
        AudiofyNavState()
    }
}
