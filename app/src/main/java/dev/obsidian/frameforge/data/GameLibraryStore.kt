package dev.obsidian.frameforge.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import org.json.JSONObject

@Immutable
data class LibraryApp(
    val packageName: String,
    val label: String,
    val versionCode: Long,
    val isGame: Boolean,
    val hidden: Boolean,
    val addable: Boolean
)

class GameLibraryStore(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("gamez_library", Context.MODE_PRIVATE)
    private val lock = Any()

    @Volatile
    private var cachedInfos: Map<String, AppInfo>? = null
    @Volatile
    private var cachedInfosAt = 0L

    fun addedPackages(): Set<String> =
        preferences.getStringSet(KEY_ADDED, emptySet())?.toSet().orEmpty()

    fun removedPackages(): Set<String> =
        preferences.getStringSet(KEY_REMOVED, emptySet())?.toSet().orEmpty()

    fun hiddenPackages(): Set<String> =
        preferences.getStringSet(KEY_HIDDEN, emptySet())?.toSet().orEmpty()

    fun add(packageName: String) {
        synchronized(lock) {
            val added = addedPackages().toMutableSet().apply { add(packageName) }
            val removed = removedPackages().toMutableSet().apply { remove(packageName) }
            preferences.edit()
                .putStringSet(KEY_ADDED, added)
                .putStringSet(KEY_REMOVED, removed)
                .apply()
        }
    }

    fun remove(packageName: String, isGame: Boolean) {
        synchronized(lock) {
            val added = addedPackages().toMutableSet().apply { remove(packageName) }
            val removed = removedPackages().toMutableSet().apply { if (isGame) add(packageName) }
            preferences.edit()
                .putStringSet(KEY_ADDED, added)
                .putStringSet(KEY_REMOVED, removed)
                .apply()
        }
    }

    fun setHidden(packageName: String, hidden: Boolean) {
        synchronized(lock) {
            val hiddenSet = hiddenPackages().toMutableSet()
            if (hidden) {
                hiddenSet.add(packageName)
            } else {
                hiddenSet.remove(packageName)
            }
            preferences.edit().putStringSet(KEY_HIDDEN, hiddenSet).apply()
        }
    }

    fun clearHidden() {
        synchronized(lock) {
            preferences.edit().putStringSet(KEY_HIDDEN, emptySet()).apply()
        }
    }

    fun library(): List<LibraryApp> {
        ensureMigration()
        val infos = installedInfoMap()
        val added = addedPackages()
        val removed = removedPackages()
        val hidden = hiddenPackages()
        val labels = cachedLabels()
        val packages = LinkedHashSet<String>()
        infos.forEach { (pkg, info) ->
            if (info.isGame && pkg !in removed) {
                packages += pkg
            }
        }
        added.forEach { pkg ->
            if (pkg !in removed && (infos.containsKey(pkg) || hidden.contains(pkg) || labels.optString(pkg, "").isNotBlank())) {
                packages += pkg
            }
        }
        hidden.forEach { packages += it }
        val games = cachedGames()
        return packages.mapNotNull { pkg ->
            val info = infos[pkg]
            val cachedLabel = labels.optString(pkg, "")
            val label = info?.label ?: cachedLabel.ifBlank { pkg }
            LibraryApp(
                packageName = pkg,
                label = label,
                versionCode = info?.versionCode ?: 0L,
                isGame = info?.isGame ?: games.contains(pkg),
                hidden = pkg in hidden,
                addable = info?.addable ?: false
            )
        }.sortedBy { it.label.lowercase() }
    }

    fun allLaunchableApps(): List<LibraryApp> {
        val infos = installedInfoMap()
        val hidden = hiddenPackages()
        return infos.values
            .filter { it.launchable }
            .map { info ->
                LibraryApp(
                    packageName = info.packageName,
                    label = info.label,
                    versionCode = info.versionCode,
                    isGame = info.isGame,
                    hidden = info.packageName in hidden,
                    addable = info.addable
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun labelOf(packageName: String): String? {
        val cached = cachedLabels().optString(packageName, "")
        if (cached.isNotBlank()) {
            return cached
        }
        cachedInfos?.get(packageName)?.let { return it.label }
        return null
    }

    private data class AppInfo(
        val packageName: String,
        val label: String,
        val versionCode: Long,
        val isGame: Boolean,
        val launchable: Boolean,
        val addable: Boolean
    )

    private fun installedInfoMap(): Map<String, AppInfo> {
        val now = SystemClock.elapsedRealtime()
        val cached = cachedInfos
        if (cached != null && now - cachedInfosAt < INFO_CACHE_TTL_MILLIS) {
            return cached
        }
        val manager = appContext.packageManager
        val packages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getInstalledPackages(
                    PackageManager.PackageInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                manager.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS)
            }
        }.getOrDefault(emptyList())
        val map = HashMap<String, AppInfo>(packages.size)
        for (packageInfo in packages) {
            val info = packageInfo.applicationInfo ?: continue
            val pkg = packageInfo.packageName
            if (pkg == appContext.packageName) {
                continue
            }
            val systemOnly = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val label = runCatching { manager.getApplicationLabel(info).toString() }.getOrDefault(pkg)
            val isGame = ((info.flags and ApplicationInfo.FLAG_IS_GAME) != 0 ||
                info.category == ApplicationInfo.CATEGORY_GAME) && !isObviousNonGame(pkg, label)
            val launchable = runCatching {
                manager.getLaunchIntentForPackage(pkg) != null
            }.getOrDefault(false)
            if (systemOnly && !isGame) {
                continue
            }
            if (!launchable && !isGame) {
                continue
            }
            val userInstalled = (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0
            map[pkg] = AppInfo(
                packageName = pkg,
                label = label,
                versionCode = packageInfo.longVersionCode,
                isGame = isGame,
                launchable = launchable,
                addable = userInstalled || (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            )
        }
        cacheLabelsAndGames(map)
        cachedInfos = map
        cachedInfosAt = now
        return map
    }

    private fun cacheLabelsAndGames(map: Map<String, AppInfo>) {
        val labels = cachedLabels()
        var changed = false
        val games = cachedGames().toMutableSet()
        for (info in map.values) {
            if (labels.optString(info.packageName) != info.label) {
                labels.put(info.packageName, info.label)
                changed = true
            }
            if (info.isGame && games.add(info.packageName)) {
                changed = true
            }
        }
        if (changed) {
            preferences.edit()
                .putString(KEY_LABELS, labels.toString())
                .putStringSet(KEY_GAMES, games)
                .apply()
        }
    }

    private fun cachedLabels(): JSONObject {
        val raw = preferences.getString(KEY_LABELS, null) ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }

    private fun cachedGames(): Set<String> =
        preferences.getStringSet(KEY_GAMES, emptySet())?.toSet().orEmpty()

    private fun ensureMigration() {
        val version = runCatching { preferences.getInt(KEY_VERSION, 1) }.getOrDefault(1)
        if (version >= 2) {
            return
        }
        val added = addedPackages().toMutableSet()
        val labels = cachedLabels()
        val cleaned = added.filterNot { pkg -> isObviousNonGame(pkg, labels.optString(pkg, "")) }
        preferences.edit()
            .putStringSet(KEY_ADDED, cleaned.toSet())
            .putInt(KEY_VERSION, 2)
            .apply()
    }

    private fun isObviousNonGame(packageName: String, label: String): Boolean {
        val pkg = packageName.lowercase()
        val name = label.lowercase()
        return NON_GAME_KEYWORDS.any { keyword -> pkg.contains(keyword) || name.contains(keyword) }
    }

    private companion object {
        const val KEY_VERSION = "library_version"
        const val INFO_CACHE_TTL_MILLIS = 15_000L
        val NON_GAME_KEYWORDS = listOf(
            "deepseek",
            "chatgpt",
            "openai",
            "assistant",
            "chatbot",
            "browser",
            "bank",
            "keyboard",
            "launcher",
            "filemanager",
            "calculator",
            "weather",
            "antivirus",
            "vpn",
            "email",
            "messenger"
        )
        const val KEY_ADDED = "added_packages"
        const val KEY_REMOVED = "removed_packages"
        const val KEY_HIDDEN = "hidden_packages"
        const val KEY_LABELS = "cached_labels"
        const val KEY_GAMES = "cached_games"
    }
}
