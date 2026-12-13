package moe.crx.overport.utils

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class ImageIOIconResizerTest {

    private fun createPng(width: Int, height: Int): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        image.createGraphics().apply {
            color = Color(0x22, 0x88, 0xEE, 0xFF)
            fillRect(0, 0, width, height)
            dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }

    @Test
    fun resizesUpscaleAndDownscaleCorrectly() {
        val small = createPng(128, 128)
        val upscaled = ImageIOIconResizer.resize(small, 512, 512)
        val decodedUp = ImageIO.read(ByteArrayInputStream(upscaled))
        assertNotNull(decodedUp)
        assertEquals(512, decodedUp.width)
        assertEquals(512, decodedUp.height)

        val large = createPng(1024, 1024)
        val downscaled = ImageIOIconResizer.resize(large, 512, 512)
        val decodedDown = ImageIO.read(ByteArrayInputStream(downscaled))
        assertNotNull(decodedDown)
        assertEquals(512, decodedDown.width)
        assertEquals(512, decodedDown.height)
    }

    @Test
    fun returnsOriginalBytesOnInvalidInputOrDimensions() {
        val invalid = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(invalid, ImageIOIconResizer.resize(invalid, 512, 512))
        assertArrayEquals(invalid, ImageIOIconResizer.resize(invalid, 0, 512))
    }
}
