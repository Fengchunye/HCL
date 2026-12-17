package top.haicube.hcl.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.AlphaComposite
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import top.haicube.hcl.desktop.data.SkinVariant

/**
 * Renders HCL's square head avatar from a Minecraft skin: base face plus the
 * outer (hat/hair) layer, with the slightly enlarged opaque-border silhouette
 * from the Android version.
 */
object SkinImages {
    fun face(skin: BufferedImage): BufferedImage? {
        if (skin.width <= 0 || skin.height <= 0 || skin.width % 64 != 0) return null
        val scale = skin.width / 64
        if (scale !in 1..4) return null
        if (skin.height != 64 * scale && skin.height != 32 * scale) return null
        val hasOuter = skin.height >= 64 * scale
        val faceSide = 8 * scale
        val base = BufferedImage(faceSide, faceSide, BufferedImage.TYPE_INT_ARGB)
        base.createGraphics().apply {
            drawImage(skin, 0, 0, faceSide, faceSide, 8 * scale, 8 * scale, 16 * scale, 16 * scale, null)
            dispose()
        }
        val outer = if (hasOuter) {
            BufferedImage(faceSide, faceSide, BufferedImage.TYPE_INT_ARGB).also { image ->
                image.createGraphics().apply {
                    drawImage(skin, 0, 0, faceSide, faceSide, 40 * scale, 8 * scale, 48 * scale, 16 * scale, null)
                    dispose()
                }
            }
        } else {
            null
        }
        val face = BufferedImage(faceSide, faceSide, BufferedImage.TYPE_INT_ARGB)
        face.createGraphics().apply {
            drawImage(base, 0, 0, null)
            if (outer != null) drawImage(outer, 0, 0, null)
            dispose()
        }
        if (outer != null && opaqueBorder(outer)) {
            val enlargedSide = 72
            val border = 4
            val enlarged = BufferedImage(enlargedSide, enlargedSide, BufferedImage.TYPE_INT_ARGB)
            val scaledOuter = scale(outer, enlargedSide)
            enlarged.createGraphics().apply {
                drawImage(scaledOuter, 0, 0, null)
                drawImage(scale(face, 64), border, border, null)
                dispose()
            }
            return scale(enlarged, 64)
        }
        return scale(face, 64)
    }

    fun defaultSkin(variant: SkinVariant): BufferedImage? {
        val name = if (variant == SkinVariant.ALEX) "alex.png" else "steve.png"
        val stream = SkinImages::class.java.classLoader.getResourceAsStream("skins/$name") ?: return null
        return stream.use { ImageIO.read(it) }
    }

    fun decodeSkin(file: File): BufferedImage? {
        if (!file.isFile) return null
        return runCatching { ImageIO.read(file) }.getOrNull()
    }

    /**
     * The cape's outward-facing panel: a 64x32 (or HD multiple) cape sheet stores
     * it at (1,1), 10x16 pixels, with one-pixel padding around it.
     */
    fun capeFace(cape: BufferedImage): BufferedImage? {
        if (cape.width <= 0 || cape.height <= 0 || cape.width % 64 != 0) return null
        val scale = cape.width / 64
        if (scale !in 1..4 || cape.height != 32 * scale) return null
        val face = BufferedImage(10 * scale, 16 * scale, BufferedImage.TYPE_INT_ARGB)
        face.createGraphics().apply {
            drawImage(cape, 0, 0, 10 * scale, 16 * scale, scale, scale, 11 * scale, 17 * scale, null)
            dispose()
        }
        return face
    }

    fun toPngBytes(image: BufferedImage): ByteArray =
        ByteArrayOutputStream().use { output ->
            ImageIO.write(image, "png", output)
            output.toByteArray()
        }

    private fun opaqueBorder(image: BufferedImage): Boolean {
        for (x in 0 until image.width) {
            if (alpha(image, x, 0) != 0) return true
            if (alpha(image, x, image.height - 1) != 0) return true
        }
        for (y in 0 until image.height) {
            if (alpha(image, 0, y) != 0) return true
            if (alpha(image, image.width - 1, y) != 0) return true
        }
        return false
    }

    private fun alpha(image: BufferedImage, x: Int, y: Int): Int = (image.getRGB(x, y) ushr 24) and 0xff

    private fun scale(source: BufferedImage, size: Int): BufferedImage {
        val target = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        target.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
            composite = AlphaComposite.Src
            drawImage(source, 0, 0, size, size, null)
            dispose()
        }
        return target
    }
}

private data class FaceKey(
    val path: String,
    val lastModified: Long,
    val variant: SkinVariant,
    val revision: Long,
)

@Composable
fun accountFace(
    skinFile: File?,
    variant: SkinVariant,
    revision: Long = 0L,
): ImageBitmap? {
    val path = skinFile?.absolutePath.orEmpty()
    val modified = runCatching { skinFile?.lastModified() ?: 0L }.getOrDefault(0L)
    val state = produceState<ImageBitmap?>(
        initialValue = null,
        key1 = FaceKey(path, modified, variant, revision),
    ) {
        value = withContext(Dispatchers.IO) {
            val raw = skinFile?.let(SkinImages::decodeSkin) ?: SkinImages.defaultSkin(variant)
            raw?.let(SkinImages::face)?.let { face ->
                Image.makeFromEncoded(SkinImages.toPngBytes(face)).toComposeImageBitmap()
            }
        }
    }
    return state.value
}

@Composable
fun rememberResourceImage(path: String): ImageBitmap? {
    val state = produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) {
            val stream = SkinImages::class.java.classLoader.getResourceAsStream(path) ?: return@withContext null
            stream.use { input ->
                Image.makeFromEncoded(input.readBytes()).toComposeImageBitmap()
            }
        }
    }
    return state.value
}
