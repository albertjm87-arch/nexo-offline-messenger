package com.nexo.messenger

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.palette.graphics.Palette
import java.io.IOException

data class NexoExtractedColors(
    val dominant: Color,
    val vibrant: Color?,
    val muted: Color?,
    val darkVibrant: Color?,
    val lightVibrant: Color?
)

object NexoColorExtractor {

    private const val MAX_IMAGE_SIZE = 512
    private const val MAX_COLORS = 16

    fun extract(
        context: Context,
        imageUri: Uri
    ): NexoExtractedColors? {

        val resolver = context.applicationContext.contentResolver

        val orientation = try {
            resolver.openInputStream(imageUri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (error: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }

        val boundsStream = resolver.openInputStream(imageUri) ?: return null
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(
                bounds.outWidth,
                bounds.outHeight
            )
            inPreferredConfig = Bitmap.Config.RGB_565
        }

        val decodeStream = resolver.openInputStream(imageUri) ?: return null
        val decodedBitmap = decodeStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null

        var processingBitmap: Bitmap? = null

        try {
            processingBitmap = orientBitmap(decodedBitmap, orientation)

            val palette = Palette.from(processingBitmap)
                .maximumColorCount(MAX_COLORS)
                .generate()

            val dominant = palette.dominantSwatch?.rgb
                ?: palette.vibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: return null

            return NexoExtractedColors(
                dominant = Color(dominant),
                vibrant = palette.vibrantSwatch?.rgb?.let { Color(it) },
                muted = palette.mutedSwatch?.rgb?.let { Color(it) },
                darkVibrant = palette.darkVibrantSwatch?.rgb?.let { Color(it) },
                lightVibrant = palette.lightVibrantSwatch?.rgb?.let { Color(it) }
            )
        } finally {
            if (processingBitmap != null &&
                processingBitmap !== decodedBitmap
            ) {
                processingBitmap.recycle()
            }
            decodedBitmap.recycle()
        }
    }

    private fun orientBitmap(
        bitmap: Bitmap,
        orientation: Int
    ): Bitmap {
        if (orientation == ExifInterface.ORIENTATION_NORMAL ||
            orientation == ExifInterface.ORIENTATION_UNDEFINED
        ) {
            return bitmap
        }

        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()

        val values = when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL ->
                floatArrayOf(-1f, 0f, width, 0f, 1f, 0f, 0f, 0f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 ->
                floatArrayOf(-1f, 0f, width, 0f, -1f, height, 0f, 0f, 1f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL ->
                floatArrayOf(1f, 0f, 0f, 0f, -1f, height, 0f, 0f, 1f)

            ExifInterface.ORIENTATION_TRANSPOSE ->
                floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

            ExifInterface.ORIENTATION_ROTATE_90 ->
                floatArrayOf(0f, -1f, height, 1f, 0f, 0f, 0f, 0f, 1f)

            ExifInterface.ORIENTATION_TRANSVERSE ->
                floatArrayOf(0f, -1f, height, -1f, 0f, width, 0f, 0f, 1f)

            ExifInterface.ORIENTATION_ROTATE_270 ->
                floatArrayOf(0f, 1f, 0f, -1f, 0f, width, 0f, 0f, 1f)

            else -> return bitmap
        }

        val matrix = Matrix().apply {
            setValues(values)
        }

        return Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
    }

    private fun calculateSampleSize(
        width: Int,
        height: Int
    ): Int {
        var sampleSize = 1L
        val imageWidth = width.toLong()
        val imageHeight = height.toLong()

        while (
            imageWidth / sampleSize > MAX_IMAGE_SIZE ||
            imageHeight / sampleSize > MAX_IMAGE_SIZE
        ) {
            sampleSize *= 2L
        }

        return sampleSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
