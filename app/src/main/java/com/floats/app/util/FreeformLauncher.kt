package com.floats.app.util

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.widget.Toast
import com.floats.app.R

object FreeformLauncher {

    const val WINDOWING_MODE_FREEFORM = 5

    fun launchApp(context: Context, packageName: String, preferFreeform: Boolean = true): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            Toast.makeText(context, R.string.toast_app_unavailable, Toast.LENGTH_SHORT).show()
            return false
        }

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        )

        if (preferFreeform) {
            val launchedFreeform = tryLaunchFreeform(context, launchIntent)
            if (launchedFreeform) return true
        }

        return try {
            val standardIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            standardIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(standardIntent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, R.string.toast_app_unavailable, Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun tryLaunchFreeform(context: Context, intent: Intent): Boolean {
        return try {
            val options = ActivityOptions.makeBasic()
            val dm = context.resources.displayMetrics
            val width = (dm.widthPixels * 0.78f).toInt().coerceAtLeast(360)
            val height = (dm.heightPixels * 0.58f).toInt().coerceAtLeast(480)
            val left = (dm.widthPixels - width) / 2
            val top = (dm.heightPixels - height) / 2
            options.launchBounds = Rect(left, top, left + width, top + height)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val method = ActivityOptions::class.java.getMethod(
                    "setLaunchWindowingMode",
                    Int::class.javaPrimitiveType
                )
                method.invoke(options, WINDOWING_MODE_FREEFORM)
            }

            context.startActivity(intent, options.toBundle())
            true
        } catch (_: Throwable) {
            false
        }
    }
}
