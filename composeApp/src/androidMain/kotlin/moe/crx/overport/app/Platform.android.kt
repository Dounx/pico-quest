package moe.crx.overport.app

import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

actual fun getPlatform(): Platform = AndroidPlatform("Android ${Build.VERSION.SDK_INT}")

actual fun ByteArray.decodeBitmap(): ImageBitmap {
    return BitmapFactory.decodeByteArray(this, 0, size).asImageBitmap()
}

actual fun ByteArray.decodeBitmapSampled(maxDimensionPx: Int): ImageBitmap? {
    if (isEmpty()) {
        return null
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(this, 0, size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return null
    }
    var sampleSize = 1
    if (maxDimensionPx > 0) {
        while (bounds.outWidth / (sampleSize * 2) >= maxDimensionPx &&
            bounds.outHeight / (sampleSize * 2) >= maxDimensionPx
        ) {
            sampleSize *= 2
        }
    }
    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }
    return BitmapFactory.decodeByteArray(this, 0, size, decodeOptions)?.asImageBitmap()
}

@Composable
actual fun screenWidthDp(): Dp {
    return LocalConfiguration.current.screenWidthDp.dp
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}