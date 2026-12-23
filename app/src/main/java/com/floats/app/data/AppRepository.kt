package com.floats.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.floats.app.model.AppInfo
import com.floats.app.model.IconShape
import com.floats.app.util.IconProcessor

class AppRepository(
    private val context: Context,
    private val prefs: OverlayPrefs
) {

    fun loadLaunchableApps(shape: IconShape = prefs.loadConfig().iconShape): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val selectedSet = prefs.loadSelectedPackages().toSet()

        val resolveInfos = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        } catch (_: Exception) {
            pm.queryIntentActivities(intent, 0)
        }

        val seenPackages = HashSet<String>()
        val result = ArrayList<AppInfo>(resolveInfos.size)

        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            if (!seenPackages.add(pkg)) continue

            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val customUri = prefs.loadCustomIconUri(pkg)
            val rawIcon = runCatching { info.loadIcon(pm) }.getOrNull()
            val maskedIcon = IconProcessor.loadMaskedDrawable(
                context = context,
                uriString = customUri,
                fallback = rawIcon,
                shape = shape
            )

            result.add(
                AppInfo(
                    packageName = pkg,
                    label = label,
                    icon = maskedIcon,
                    isSelected = selectedSet.contains(pkg),
                    customIconUri = customUri
                )
            )
        }

        return result.sortedWith(
            compareByDescending<AppInfo> { it.isSelected }
                .thenBy { it.label.lowercase() }
        )
    }

    fun loadSelectedApps(shape: IconShape = prefs.loadConfig().iconShape): List<AppInfo> {
        val allApps = loadLaunchableApps(shape)
        val selectedOrder = prefs.loadSelectedPackages()
        if (selectedOrder.isEmpty()) {
            return allApps.take(8)
        }
        val byPkg = allApps.associateBy { it.packageName }
        return selectedOrder.mapNotNull { byPkg[it] }
    }
}
