package com.akinachan.ecard.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.akinachan.ecard.R
import java.io.ByteArrayOutputStream

/** Decodes, validates, downsamples, and compresses user-selected card artwork images. */
object ArtworkDecoder {
    private const val MAX_INPUT_BYTES = 12 * 1024 * 1024
    private const val MAX_DIMENSION_PX = 1600
    private const val JPEG_QUALITY = 88

    fun decodeJpeg(context: Context, uri: Uri): ByteArray {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                require(out.size() <= MAX_INPUT_BYTES) {
                    context.getString(R.string.error_image_too_large)
                }
            }
            out.toByteArray()
        } ?: error(context.getString(R.string.error_image_open))

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            context.getString(R.string.error_image_unsupported)
        }

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_DIMENSION_PX) {
            sample *= 2
        }

        val bitmap = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: error(context.getString(R.string.error_image_read))

        val out = ByteArrayOutputStream()
        try {
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        } finally {
            bitmap.recycle()
        }
        return out.toByteArray()
    }
}
