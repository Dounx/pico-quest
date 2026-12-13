package moe.crx.overport.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import moe.crx.overport.patches.IconResizer
import java.io.ByteArrayOutputStream

object BitmapIconResizer : IconResizer {

    override fun resize(bytes: ByteArray, width: Int, height: Int): ByteArray {
        if (bytes.isEmpty() || width <= 0 || height <= 0) {
            return bytes
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        var scaled: Bitmap? = null
        return try {
            val target = if (decoded.width == width && decoded.height == height) {
                decoded
            } else {
                Bitmap.createScaledBitmap(decoded, width, height, true).also { scaled = it }
            }
            val baos = ByteArrayOutputStream()
            if (target.compress(Bitmap.CompressFormat.PNG, 100, baos)) {
                baos.toByteArray()
            } else {
                bytes
            }
        } finally {
            scaled?.let {
                if (it !== decoded && !it.isRecycled) {
                    it.recycle()
                }
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }
}