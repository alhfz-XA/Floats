package com.floats.app.model

import android.graphics.drawable.Drawable

data class AppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSelected: Boolean = false,
    val customIconUri: String? = null
)
