package com.floats.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.floats.app.model.AppInfo
import com.floats.app.model.IconShape
import com.floats.app.util.IconProcessor

class AppRepository(
    private val context: Context,
    private val prefs: OverlayPrefs
) {

    private val packageManager: PackageManager = context.packageManager

    fun loadLaunchableApps(shape: IconShape): List<AppInfo> {
        val selectedSet = prefs.loadSelectedPackages().toSet()
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }

        val uniqueByPkg = LinkedHashMap<String, AppInfo>()
        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName?.trim().orEmpty()
            if (pkg.isEmpty() || pkg == context.packageName || uniqueByPkg.containsKey(pkg)) {
                continue
            }
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            val rawIcon = runCatching { info.loadIcon(packageManager) }.getOrNull()
            val icon = buildIcon(pkg, rawIcon, shape)
            uniqueByPkg[pkg] = AppInfo(
                packageName = pkg,
                label = label,
                icon = icon,
                isSelected = selectedSet.contains(pkg)
            )
        }

        return uniqueByPkg.values.sortedBy { it.label.lowercase() }
    }

    fun loadSelectedApps(shape: IconShape): List<AppInfo> {
        val selectedPackages = prefs.loadSelectedPackages()
        if (selectedPackages.isEmpty()) return emptyList()

        val result = ArrayList<AppInfo>(selectedPackages.size)
        for (pkg in selectedPackages) {
            val appInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getApplicationInfo(
                        pkg,
                        PackageManager.ApplicationInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getApplicationInfo(pkg, 0)
                }
            }.getOrNull()

            val label = appInfo?.let {
                runCatching { packageManager.getApplicationLabel(it)?.toString() }.getOrNull()
            }?.trim().orEmpty().ifEmpty { pkg }

            val rawIcon = appInfo?.let {
                runCatching { packageManager.getApplicationIcon(it) }.getOrNull()
            } ?: runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()

            val icon = buildIcon(pkg, rawIcon, shape)
            result.add(
                AppInfo(
                    packageName = pkg,
                    label = label,
                    icon = icon,
                    isSelected = true
                )
            )
        }
        return result
    }

    private fun buildIcon(packageName: String, fallback: Drawable?, shape: IconShape): Drawable? {
        val customUri = prefs.loadCustomIconUri(packageName)
        if (!customUri.isNullOrBlank()) {
            val masked = IconProcessor.loadMaskedDrawable(
                context = context,
                uriString = customUri,
                fallback = fallback,
                shape = shape
            )
            if (masked != null) return masked
        }
        return fallback
    }
}
