package dev.obsidian.frameforge.booster

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Immutable
import dev.obsidian.frameforge.privileged.PrivilegedBridge
import dev.obsidian.frameforge.shizuku.PrivilegedPayload
import dev.obsidian.frameforge.shizuku.SystemMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class BoosterApp(
    val packageName: String,
    val label: String,
    val versionCode: Long
)

@Immutable
data class BoostResult(
    val appsStopped: Int = 0,
    val ramBeforeMb: Long = 0,
    val ramAfterMb: Long = 0,
    val ramFreedMb: Long = 0,
    val cacheFreedMb: Long = 0,
    val durationMs: Long = 0,
    val targets: Int = 0,
    val success: Boolean = false,
    val error: String = ""
)

@Immutable
data class BoosterState(
    val apps: List<BoosterApp> = emptyList(),
    val loading: Boolean = true,
    val disabledPackages: Set<String> = emptySet(),
    val runningPackages: Set<String> = emptySet(),
    val autoBoost: Boolean = false,
    val boosting: Boolean = false,
    val lastResult: BoostResult? = null,
    val targetGame: String = ""
)

class BoosterManager(
    context: Context,
    private val bridge: PrivilegedBridge
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("gamez_booster", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(BoosterState())
    val state: StateFlow<BoosterState> = mutableState.asStateFlow()

    init {
        scope.launch {
            val disabled = preferences.getStringSet(KEY_DISABLED, emptySet())?.toSet().orEmpty()
            mutableState.update {
                it.copy(
                    disabledPackages = disabled,
                    autoBoost = preferences.getBoolean(KEY_AUTO_BOOST, false),
                    lastResult = loadLastResult()
                )
            }
        }
    }

    fun refreshApps() {
        scope.launch {
            val started = android.os.SystemClock.elapsedRealtime()
            val apps = scanCandidates()
            mutableState.update { it.copy(apps = apps, loading = false) }
            Log.i(TAG, "booster apps loaded ms=${android.os.SystemClock.elapsedRealtime() - started} apps=${apps.size}")
        }
    }

    fun refreshRunning() {
        scope.launch {
            val service = bridge.service()
            val running = if (service == null) {
                emptySet()
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val payload = PrivilegedPayload.parse(service.queryRunningPackages())
                        payload["packages"].orEmpty()
                            .split(',')
                            .filter { it.isNotBlank() }
                            .toSet()
                    }.getOrDefault(emptySet())
                }
            }
            mutableState.update { it.copy(runningPackages = running) }
        }
    }

    fun readSystemMetrics(): SystemMetrics? {
        val service = bridge.service() ?: return null
        return runCatching {
            SystemMetrics.parse(service.readSystemMetrics())
        }.getOrNull()
    }

    fun setEnabled(packageName: String, enabled: Boolean) {
        val disabled = mutableState.value.disabledPackages.toMutableSet()
        if (enabled) {
            disabled.remove(packageName)
        } else {
            disabled.add(packageName)
        }
        storeDisabled(disabled)
        mutableState.update { it.copy(disabledPackages = disabled) }
    }

    fun selectAll() {
        storeDisabled(emptySet())
        mutableState.update { it.copy(disabledPackages = emptySet()) }
    }

    fun deselectAll() {
        val all = mutableState.value.apps.map { it.packageName }.toSet()
        storeDisabled(all)
        mutableState.update { it.copy(disabledPackages = all) }
    }

    fun setAutoBoost(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AUTO_BOOST, enabled).apply()
        mutableState.update { it.copy(autoBoost = enabled) }
    }

    fun setTargetGame(packageName: String) {
        mutableState.update { it.copy(targetGame = packageName) }
    }

    fun selectedPackages(excludePackage: String = ""): List<String> {
        val current = mutableState.value
        return current.apps
            .map { it.packageName }
            .filter { it !in current.disabledPackages && it != excludePackage && it != appContext.packageName }
    }

    fun boostNow(excludePackage: String = "", onComplete: ((BoostResult) -> Unit)? = null) {
        if (mutableState.value.boosting) {
            onComplete?.invoke(
                mutableState.value.lastResult ?: BoostResult(success = false, error = "Boost already running")
            )
            return
        }
        mutableState.update { it.copy(boosting = true) }
        scope.launch {
            val targets = selectedPackages(excludePackage)
            val allCandidates = mutableState.value.apps.map { it.packageName }
            val targetsSet = targets.toSet()
            val protectedPackages = allCandidates
                .filter { it !in targetsSet }
                .plus(appContext.packageName)
                .distinct()
            Log.i(
                TAG,
                "boost start exclude=$excludePackage targets=${targets.size} protected=${protectedPackages.size} excludePresent=${excludePackage in targetsSet}"
            )
            val service = bridge.service()
            val result = if (service == null) {
                BoostResult(success = false, error = "Privileged engine offline", targets = targets.size)
            } else {
                withContext(Dispatchers.IO) {
                    val bundle = runCatching {
                        service.executeDeepBoost(
                            targets.joinToString(","),
                            protectedPackages.joinToString(",")
                        )
                    }.onFailure { error -> Log.w(TAG, "deep boost failed", error) }.getOrNull()
                    if (bundle == null) {
                        BoostResult(success = false, error = "Deep boost call failed", targets = targets.size)
                    } else {
                        BoostResult(
                            appsStopped = bundle.getInt("appsStopped", 0),
                            ramBeforeMb = bundle.getLong("ramBeforeMb", 0L),
                            ramAfterMb = bundle.getLong("ramAfterMb", 0L),
                            ramFreedMb = bundle.getLong("ramFreedMb", 0L),
                            cacheFreedMb = bundle.getLong("cacheFreedMb", 0L),
                            durationMs = bundle.getLong("durationMs", 0L),
                            targets = bundle.getInt("targets", targets.size),
                            success = true
                        )
                    }
                }
            }
            storeLastResult(result)
            Log.i(
                TAG,
                "boost result success=${result.success} appsStopped=${result.appsStopped} ram=${result.ramBeforeMb}->${result.ramAfterMb}MB " +
                    "freed=${result.ramFreedMb}MB cache=${result.cacheFreedMb}MB durationMs=${result.durationMs}"
            )
            mutableState.update { it.copy(boosting = false, lastResult = result) }
            refreshRunning()
            onComplete?.invoke(result)
        }
    }

    private fun scanCandidates(): List<BoosterApp> {
        val manager = appContext.packageManager
        val packages = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                manager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                manager.getInstalledPackages(0)
            }
        }.getOrDefault(emptyList())
        val excluded = criticalPackages(manager)
        return packages.asSequence()
            .mapNotNull { packageInfo ->
                val info = packageInfo.applicationInfo ?: return@mapNotNull null
                if (!isCandidate(info, excluded)) {
                    return@mapNotNull null
                }
                BoosterApp(
                    packageName = info.packageName,
                    label = runCatching { manager.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
                    versionCode = packageInfo.longVersionCode
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private fun isCandidate(info: ApplicationInfo, excluded: Set<String>): Boolean {
        if (info.packageName in excluded) {
            return false
        }
        val lower = info.packageName.lowercase()
        if (lower.contains("webview") || lower.contains("trichrome")) {
            return false
        }
        val systemOnly = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        if (systemOnly) {
            return false
        }
        if (info.uid == 0) {
            return false
        }
        return (info.flags and ApplicationInfo.FLAG_HAS_CODE) != 0 ||
            appContext.packageManager.getLaunchIntentForPackage(info.packageName) != null
    }

    private fun criticalPackages(manager: PackageManager): Set<String> {
        val excluded = HashSet<String>()
        excluded += appContext.packageName
        excluded += "android"
        excluded += "com.android.systemui"
        excluded += "com.android.permissioncontroller"
        excluded += "com.google.android.permissioncontroller"
        excluded += "com.android.providers.settings"
        excluded += "com.android.settings"
        excluded += "com.android.shell"
        excluded += "com.android.webview"
        excluded += "com.google.android.webview"
        excluded += "com.google.android.trichromelibrary"
        excluded += "com.google.android.trichromelibrary_540100000"
        excluded += "com.google.android.gms"
        excluded += "com.google.android.gsf"
        excluded += "com.android.vending"
        excluded += "com.google.android.ext.services"
        excluded += "com.google.android.ext.shared"
        excluded += "com.google.android.modulemetadata"
        val home = manager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        if (!home.isNullOrBlank()) {
            excluded += home
        }
        val defaultIme = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        defaultIme?.substringBefore('/')?.takeIf { it.isNotBlank() }?.let { excluded += it }
        val imm = appContext.getSystemService(InputMethodManager::class.java)
        runCatching { imm?.enabledInputMethodList }.getOrNull().orEmpty().forEach { excluded += it.packageName }
        runCatching { imm?.inputMethodList }.getOrNull().orEmpty().forEach { excluded += it.packageName }
        return excluded
    }

    private fun storeDisabled(disabled: Set<String>) {
        preferences.edit().putStringSet(KEY_DISABLED, disabled).apply()
    }

    private fun storeLastResult(result: BoostResult) {
        if (!result.success) {
            return
        }
        preferences.edit()
            .putInt(KEY_LAST_STOPPED, result.appsStopped)
            .putLong(KEY_LAST_RAM_BEFORE, result.ramBeforeMb)
            .putLong(KEY_LAST_RAM_AFTER, result.ramAfterMb)
            .putLong(KEY_LAST_RAM_FREED, result.ramFreedMb)
            .putLong(KEY_LAST_CACHE_FREED, result.cacheFreedMb)
            .putLong(KEY_LAST_DURATION, result.durationMs)
            .putInt(KEY_LAST_TARGETS, result.targets)
            .putBoolean(KEY_LAST_VALID, true)
            .apply()
    }

    private fun loadLastResult(): BoostResult? {
        if (!preferences.getBoolean(KEY_LAST_VALID, false)) {
            return null
        }
        return BoostResult(
            appsStopped = preferences.getInt(KEY_LAST_STOPPED, 0),
            ramBeforeMb = preferences.getLong(KEY_LAST_RAM_BEFORE, 0L),
            ramAfterMb = preferences.getLong(KEY_LAST_RAM_AFTER, 0L),
            ramFreedMb = preferences.getLong(KEY_LAST_RAM_FREED, 0L),
            cacheFreedMb = preferences.getLong(KEY_LAST_CACHE_FREED, 0L),
            durationMs = preferences.getLong(KEY_LAST_DURATION, 0L),
            targets = preferences.getInt(KEY_LAST_TARGETS, 0),
            success = true
        )
    }

    companion object {
        private const val TAG = "GameZBooster"
        private const val KEY_DISABLED = "disabled_packages"
        private const val KEY_AUTO_BOOST = "auto_boost"
        private const val KEY_LAST_STOPPED = "last_stopped"
        private const val KEY_LAST_RAM_BEFORE = "last_ram_before"
        private const val KEY_LAST_RAM_AFTER = "last_ram_after"
        private const val KEY_LAST_RAM_FREED = "last_ram_freed"
        private const val KEY_LAST_CACHE_FREED = "last_cache_freed"
        private const val KEY_LAST_DURATION = "last_duration"
        private const val KEY_LAST_TARGETS = "last_targets"
        private const val KEY_LAST_VALID = "last_valid"
    }
}
