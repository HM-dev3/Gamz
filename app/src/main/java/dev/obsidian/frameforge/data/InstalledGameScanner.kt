package dev.obsidian.frameforge.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledGameScanner(private val context: Context) {

    suspend fun scanGames(): List<InstalledGame> = withContext(Dispatchers.IO) {
        scan(gamesOnly = true)
    }

    suspend fun scanLaunchableApps(): List<InstalledGame> = withContext(Dispatchers.IO) {
        scan(gamesOnly = false)
    }

    private fun scan(gamesOnly: Boolean): List<InstalledGame> {
        val manager = context.packageManager
        val applications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            manager.getInstalledApplications(0)
        }

        return applications.asSequence()
            .filter { it.packageName != context.packageName }
            .filter { info ->
                if (gamesOnly) {
                    info.isGame()
                } else {
                    manager.getLaunchIntentForPackage(info.packageName) != null
                }
            }
            .map { info ->
                InstalledGame(
                    packageName = info.packageName,
                    label = manager.getApplicationLabel(info).toString(),
                    icon = runCatching { info.loadIcon(manager) }.getOrNull(),
                    detectedAsGame = info.isGame()
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private fun ApplicationInfo.isGame(): Boolean =
        (flags and ApplicationInfo.FLAG_IS_GAME) != 0 ||
            category == ApplicationInfo.CATEGORY_GAME
}
