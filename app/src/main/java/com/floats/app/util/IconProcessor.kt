package com.floats.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import com.floats.app.model.IconShape
import kotlin.math.min

object IconProcessor {

    private const val MAX_ICON_PX = 192

    fun loadMaskedDrawable(
        context: Context,
        uriString: String?,
        fallback: Drawable?,
        shape: IconShape
    ): Drawable? {
        val rawBitmap = if (!uriString.isNullOrBlank()) {
            decodeSafeBitmap(context, Uri.parse(uriString), MAX_ICON_PX)
        } else {
            null
        } ?: drawableToBitmap(fallback, MAX_ICON_PX) ?: return fallback

        val cropped = cropToSquare(rawBitmap)
        if (cropped !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }

        val masked = applyShapeMask(cropped, shape)
        if (masked !== cropped && !cropped.isRecycled) {
            cropped.recycle()
        }
        return BitmapDrawable(context.resources, masked)
    }

    fun decodeSafeBitmap(context: Context, uri: Uri, targetSizePx: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            while (
                (boundsOpts.outWidth / sampleSize) > targetSizePx * 2 &&
                (boundsOpts.outHeight / sampleSize) > targetSizePx * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: SecurityException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable?, targetSizePx: Int): Bitmap? {
        if (drawable == null) return null
        return try {
            val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(targetSizePx) ?: targetSizePx
            val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(targetSizePx) ?: targetSizePx
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun cropToSquare(source: Bitmap): Bitmap {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        return try {
            val square = Bitmap.createBitmap(source, x, y, side, side)
            if (side > MAX_ICON_PX) {
                val scaled = Bitmap.createScaledBitmap(square, MAX_ICON_PX, MAX_ICON_PX, true)
                if (scaled !== square) square.recycle()
                scaled
            } else {
                square
            }
        } catch (_: OutOfMemoryError) {
            source
        }
    }

    private fun applyShapeMask(source: Bitmap, shape: IconShape): Bitmap {
        val width = source.width.coerceAtLeast(1)
        val height = if (shape == IconShape.RECTANGLE) {
            (width * 0.82f).toInt().coerceAtLeast(1)
        } else {
            source.height.coerceAtLeast(1)
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val path = Path()
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())

        when (shape) {
            IconShape.ROUND -> {
                path.addOval(rect, Path.Direction.CW)
            }
            IconShape.SQUARE -> {
                val r = width * 0.12f
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
            IconShape.SQUIRCLE -> {
                val r = width * 0.28f
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
            IconShape.RECTANGLE -> {
                val r = height * 0.22f
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
        }

        canvas.clipPath(path)
        val topOffset = (height - source.height) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, 0f, topOffset, paint)
        return output
    }
}
