package top.haicube.hcl.desktop.ui

import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import top.haicube.hcl.desktop.data.SkinVariant

/**
 * Small CPU renderer for the account page's 3D skin preview.
 *
 * A Minecraft skin is an unfolded set of cuboids. For an orthographic camera,
 * each face remains a parallelogram, so every face texture can be drawn with
 * Java2D's affine image transform after the faces are sorted back-to-front by
 * depth. This keeps the preview crisp at arbitrary sizes and makes dragging
 * cheap enough to update continuously.
 */
object Skin3DRenderer {
    /** skinview3d's CapeObject default: the bottom swings away from the back. */
    private const val CAPE_TILT_DEGREES = 10.8f
    private const val CAPE_PIVOT_Y = 12f
    private const val CAPE_PIVOT_Z = -2f

    internal data class Vec3(val x: Float, val y: Float, val z: Float)

    private data class UvRect(
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
    )

    private data class BoxUv(
        val front: UvRect,
        val back: UvRect,
        val left: UvRect,
        val right: UvRect,
        val top: UvRect,
        val bottom: UvRect,
    )

    private data class Cuboid(
        val minX: Float,
        val minY: Float,
        val minZ: Float,
        val maxX: Float,
        val maxY: Float,
        val maxZ: Float,
    )

    private data class FacePatch(
        val corners: Array<Vec3>,
        val uv: UvRect,
        val mirrorU: Boolean,
        val rotateUv180: Boolean,
    )

    private data class ProjectedFace(
        val image: BufferedImage,
        val points: List<ProjectedPoint>,
        val depth: Float,
    )

    private data class ProjectedPoint(
        val x: Float,
        val y: Float,
        val depth: Float,
    )

    internal data class Skin3DModel(val faces: List<Skin3DFace>)

    internal data class Skin3DFace(
        val image: BufferedImage,
        val corners: Array<Vec3>,
    )

    /** Builds the face list once for a skin; the result is reused while dragging. */
    internal fun buildModel(
        skin: BufferedImage,
        variant: SkinVariant,
        cape: BufferedImage? = null,
    ): Skin3DModel? {
        if (skin.width <= 0 || skin.height <= 0 || skin.width % 64 != 0) return null
        val textureScale = skin.width / 64f
        if (textureScale !in 1f..4f) return null
        val expected64 = (64 * textureScale).toInt()
        val expected32 = (32 * textureScale).toInt()
        if (skin.height != expected64 && skin.height != expected32) return null
        val legacy = skin.height == expected32
        val armWidth = if (variant == SkinVariant.ALEX) 3f else 4f
        val faces = mutableListOf<Skin3DFace>()

        fun add(cuboid: Cuboid, uv: BoxUv, mirrorU: Boolean = false) {
            for (patch in cuboidFaces(cuboid, uv, mirrorU)) {
                val image = faceImage(
                    skin = skin,
                    uv = patch.uv,
                    textureScale = textureScale,
                    mirrorU = patch.mirrorU,
                    rotateUv180 = patch.rotateUv180,
                ) ?: continue
                faces += Skin3DFace(image = image, corners = patch.corners)
            }
        }

        add(
            Cuboid(-4f, 12f, -4f, 4f, 20f, 4f),
            headUv(layer = false),
        )
        add(
            Cuboid(-4f, 0f, -2f, 4f, 12f, 2f),
            bodyUv(layer = false),
        )
        val rightArmMin = -4f - armWidth
        val leftArmMax = 4f + armWidth
        add(
            Cuboid(rightArmMin, 0f, -2f, -4f, 12f, 2f),
            rightArmUv(layer = false, armWidth = armWidth),
        )
        add(
            Cuboid(4f, 0f, -2f, leftArmMax, 12f, 2f),
            if (legacy) rightArmUv(layer = false, armWidth = armWidth) else leftArmUv(layer = false, armWidth = armWidth),
            mirrorU = legacy,
        )
        add(
            Cuboid(-4f, -12f, -2f, 0f, 0f, 2f),
            rightLegUv(layer = false),
        )
        add(
            Cuboid(0f, -12f, -2f, 4f, 0f, 2f),
            if (legacy) rightLegUv(layer = false) else leftLegUv(layer = false),
            mirrorU = legacy,
        )

        if (!legacy) {
            add(
                inflate(Cuboid(-4f, 12f, -4f, 4f, 20f, 4f), 0.5f),
                headUv(layer = true),
            )
            add(
                inflate(Cuboid(-4f, 0f, -2f, 4f, 12f, 2f), 0.28f),
                bodyUv(layer = true),
            )
            add(
                inflate(Cuboid(rightArmMin, 0f, -2f, -4f, 12f, 2f), 0.24f),
                rightArmUv(layer = true, armWidth = armWidth),
            )
            add(
                inflate(Cuboid(4f, 0f, -2f, leftArmMax, 12f, 2f), 0.24f),
                leftArmUv(layer = true, armWidth = armWidth),
            )
            add(
                inflate(Cuboid(-4f, -12f, -2f, 0f, 0f, 2f), 0.24f),
                rightLegUv(layer = true),
            )
            add(
                inflate(Cuboid(0f, -12f, -2f, 4f, 0f, 2f), 0.24f),
                leftLegUv(layer = true),
            )
        }

        if (cape != null) {
            if (cape.width > 0 && cape.width % 64 == 0) {
                val capeScale = cape.width / 64
                if (capeScale in 1..4 && cape.height == 32 * capeScale) {
                    // The vanilla cape is a 10x16x1 box whose sheet is 64x32. Its
                    // texture is laid out in the box's unrotated frame, so build that
                    // box first and apply skinview3d's CapeObject rotation afterwards:
                    // 180 degrees around Y, then the default 10.8-degree outward tilt.
                    val tilt = (CAPE_TILT_DEGREES * Math.PI / 180.0).toFloat()
                    val tiltSin = sin(tilt)
                    val tiltCos = cos(tilt)
                    val capeBox = Cuboid(-5f, -16f, 0f, 5f, 0f, 1f)
                    for (patch in cuboidFaces(capeBox, capeUv(), mirrorU = false)) {
                        val image = faceImage(
                            skin = cape,
                            uv = patch.uv,
                            textureScale = capeScale.toFloat(),
                            mirrorU = patch.mirrorU,
                            rotateUv180 = patch.rotateUv180,
                        ) ?: continue
                        val corners = patch.corners.map { corner ->
                            val flippedX = -corner.x
                            val flippedZ = -corner.z
                            val tiltedY = corner.y * tiltCos - flippedZ * tiltSin
                            val tiltedZ = corner.y * tiltSin + flippedZ * tiltCos
                            Vec3(
                                x = flippedX,
                                y = CAPE_PIVOT_Y + tiltedY,
                                z = CAPE_PIVOT_Z + tiltedZ,
                            )
                        }.toTypedArray()
                        faces += Skin3DFace(image = image, corners = corners)
                    }
                }
            }
        }

        return Skin3DModel(faces)
    }

    internal fun render(
        model: Skin3DModel,
        width: Int,
        height: Int,
        yawDegrees: Float,
        pitchDegrees: Float,
    ): BufferedImage {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        val output = BufferedImage(safeWidth, safeHeight, BufferedImage.TYPE_INT_ARGB)
        val graphics = output.createGraphics()
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON,
            )
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR,
            )
            val yaw = Math.toRadians(yawDegrees.toDouble()).toFloat()
            val pitch = Math.toRadians(pitchDegrees.toDouble()).toFloat()
            val scale = min(safeWidth / 24f, safeHeight / 40f)
            val centerX = safeWidth / 2f
            val centerY = safeHeight / 2f
            val projected = model.faces.mapNotNull { face ->
                val points = face.corners.map { corner ->
                    project(corner, yaw, pitch, centerX, centerY, scale)
                }
                if (points.any { !it.x.isFinite() || !it.y.isFinite() || !it.depth.isFinite() }) {
                    null
                } else {
                    ProjectedFace(
                        image = face.image,
                        points = points,
                        depth = points.sumOf { it.depth.toDouble() }.toFloat() / points.size,
                    )
                }
            }.sortedBy { it.depth }
            for (face in projected) {
                drawFace(graphics, face)
            }
        } finally {
            graphics.dispose()
        }
        return output
    }

    /** Convenience entry point for renderer verification and standalone previews. */
    fun renderPreview(
        skin: BufferedImage,
        variant: SkinVariant,
        width: Int,
        height: Int,
        yawDegrees: Float,
        pitchDegrees: Float,
        cape: BufferedImage? = null,
    ): BufferedImage? {
        val model = buildModel(skin, variant, cape) ?: return null
        return render(model, width, height, yawDegrees, pitchDegrees)
    }

    private fun drawFace(graphics: Graphics2D, face: ProjectedFace) {
        val points = face.points
        if (points.size != 4) return
        val topLeft = points[3]
        val topRight = points[2]
        val bottomLeft = points[0]
        val width = face.image.width.toDouble()
        val height = face.image.height.toDouble()
        if (width <= 0.0 || height <= 0.0) return
        val m00 = (topRight.x - topLeft.x) / width
        val m10 = (topRight.y - topLeft.y) / width
        val m01 = (bottomLeft.x - topLeft.x) / height
        val m11 = (bottomLeft.y - topLeft.y) / height
        if (!m00.isFinite() || !m10.isFinite() || !m01.isFinite() || !m11.isFinite()) return
        val transform = AffineTransform(
            m00,
            m10,
            m01,
            m11,
            topLeft.x.toDouble(),
            topLeft.y.toDouble(),
        )
        graphics.drawImage(face.image, transform, null)
    }

    private fun project(
        point: Vec3,
        yaw: Float,
        pitch: Float,
        centerX: Float,
        centerY: Float,
        scale: Float,
    ): ProjectedPoint {
        val yawSin = sin(yaw)
        val yawCos = cos(yaw)
        val pitchSin = sin(pitch)
        val pitchCos = cos(pitch)
        val centeredY = point.y - 4f
        val x = yawCos * point.x + yawSin * point.z
        val z = -yawSin * point.x + yawCos * point.z
        val y = pitchCos * centeredY - pitchSin * z
        val depth = pitchSin * centeredY + pitchCos * z
        return ProjectedPoint(
            x = centerX + x * scale,
            y = centerY - y * scale,
            depth = depth,
        )
    }

    private fun cuboidFaces(cuboid: Cuboid, uv: BoxUv, mirrorU: Boolean): List<FacePatch> {
        val x0 = cuboid.minX
        val x1 = cuboid.maxX
        val y0 = cuboid.minY
        val y1 = cuboid.maxY
        val z0 = cuboid.minZ
        val z1 = cuboid.maxZ
        return listOf(
            FacePatch(
                arrayOf(
                    Vec3(x0, y0, z1),
                    Vec3(x1, y0, z1),
                    Vec3(x1, y1, z1),
                    Vec3(x0, y1, z1),
                ),
                uv.front,
                mirrorU,
                rotateUv180 = false,
            ),
            FacePatch(
                arrayOf(
                    Vec3(x1, y0, z0),
                    Vec3(x0, y0, z0),
                    Vec3(x0, y1, z0),
                    Vec3(x1, y1, z0),
                ),
                uv.back,
                mirrorU,
                rotateUv180 = false,
            ),
            FacePatch(
                arrayOf(
                    Vec3(x1, y0, z1),
                    Vec3(x1, y0, z0),
                    Vec3(x1, y1, z0),
                    Vec3(x1, y1, z1),
                ),
                uv.left,
                mirrorU,
                rotateUv180 = false,
            ),
            FacePatch(
                arrayOf(
                    Vec3(x0, y0, z0),
                    Vec3(x0, y0, z1),
                    Vec3(x0, y1, z1),
                    Vec3(x0, y1, z0),
                ),
                uv.right,
                mirrorU,
                rotateUv180 = false,
            ),
            FacePatch(
                arrayOf(
                    Vec3(x0, y1, z1),
                    Vec3(x1, y1, z1),
                    Vec3(x1, y1, z0),
                    Vec3(x0, y1, z0),
                ),
                uv.top,
                mirrorU,
                rotateUv180 = false,
            ),
            FacePatch(
                arrayOf(
                    Vec3(x0, y0, z0),
                    Vec3(x1, y0, z0),
                    Vec3(x1, y0, z1),
                    Vec3(x0, y0, z1),
                ),
                uv.bottom,
                mirrorU,
                rotateUv180 = true,
            ),
        )
    }

    private fun faceImage(
        skin: BufferedImage,
        uv: UvRect,
        textureScale: Float,
        mirrorU: Boolean,
        rotateUv180: Boolean,
    ): BufferedImage? {
        val x = (uv.x * textureScale).toInt().coerceIn(0, skin.width)
        val y = (uv.y * textureScale).toInt().coerceIn(0, skin.height)
        val width = (uv.width * textureScale).toInt().coerceAtLeast(1)
        val height = (uv.height * textureScale).toInt().coerceAtLeast(1)
        if (x + width > skin.width || y + height > skin.height) return null
        var image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        var graphics = image.createGraphics()
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR,
            )
            graphics.drawImage(
                skin,
                0,
                0,
                width,
                height,
                x,
                y,
                x + width,
                y + height,
                null,
            )
        } finally {
            graphics.dispose()
        }
        if (mirrorU) image = flipHorizontal(image)
        if (rotateUv180) image = rotate180(image)
        return image
    }

    private fun flipHorizontal(source: BufferedImage): BufferedImage {
        val output = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = output.createGraphics()
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR,
            )
            graphics.translate(source.width, 0)
            graphics.scale(-1.0, 1.0)
            graphics.drawImage(source, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        return output
    }

    private fun rotate180(source: BufferedImage): BufferedImage {
        val output = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = output.createGraphics()
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR,
            )
            graphics.translate(source.width, source.height)
            graphics.rotate(Math.PI)
            graphics.drawImage(source, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        return output
    }

    private fun inflate(cuboid: Cuboid, amount: Float) = Cuboid(
        minX = cuboid.minX - amount,
        minY = cuboid.minY - amount,
        minZ = cuboid.minZ - amount,
        maxX = cuboid.maxX + amount,
        maxY = cuboid.maxY + amount,
        maxZ = cuboid.maxZ + amount,
    )

    private fun headUv(layer: Boolean): BoxUv {
        val x = if (layer) 32f else 0f
        return BoxUv(
            front = uv(x + 8f, 8f, 8f, 8f),
            back = uv(x + 24f, 8f, 8f, 8f),
            left = uv(x + 16f, 8f, 8f, 8f),
            right = uv(x, 8f, 8f, 8f),
            top = uv(x + 8f, 0f, 8f, 8f),
            bottom = uv(x + 16f, 0f, 8f, 8f),
        )
    }

    private fun bodyUv(layer: Boolean): BoxUv {
        val y = if (layer) 32f else 16f
        return BoxUv(
            front = uv(20f, y + 4f, 8f, 12f),
            back = uv(32f, y + 4f, 8f, 12f),
            left = uv(28f, y + 4f, 4f, 12f),
            right = uv(16f, y + 4f, 4f, 12f),
            top = uv(20f, y, 8f, 4f),
            bottom = uv(28f, y, 8f, 4f),
        )
    }

    /**
     * UV layout from skinview3d's setCapeUVs(box, 0, 0, 10, 16, 1) on a 64x32
     * sheet. The box is still in its unrotated frame: its +z face is the cape's
     * outward side (1,1), and the -z face (12,1) is the inner side that touches
     * the player's back. The 180-degree Y rotation in buildModel swaps them into
     * the -z/+z sides of the player.
     */
    private fun capeUv(): BoxUv = BoxUv(
        front = uv(1f, 1f, 10f, 16f),
        back = uv(12f, 1f, 10f, 16f),
        left = uv(11f, 1f, 1f, 16f),
        right = uv(0f, 1f, 1f, 16f),
        top = uv(1f, 0f, 10f, 1f),
        bottom = uv(11f, 0f, 10f, 1f),
    )

    private fun rightArmUv(layer: Boolean, armWidth: Float): BoxUv {
        val y = if (layer) 32f else 16f
        val x1 = 44f + armWidth
        return BoxUv(
            front = uv(44f, y + 4f, armWidth, 12f),
            back = uv(x1 + 4f, y + 4f, armWidth, 12f),
            left = uv(x1, y + 4f, 4f, 12f),
            right = uv(40f, y + 4f, 4f, 12f),
            top = uv(44f, y, armWidth, 4f),
            bottom = uv(x1, y, armWidth, 4f),
        )
    }

    private fun leftArmUv(layer: Boolean, armWidth: Float): BoxUv {
        val x = if (layer) 48f else 32f
        val x1 = x + 4f + armWidth
        return BoxUv(
            front = uv(x + 4f, 52f, armWidth, 12f),
            back = uv(x1 + 4f, 52f, armWidth, 12f),
            left = uv(x1, 52f, 4f, 12f),
            right = uv(x, 52f, 4f, 12f),
            top = uv(x + 4f, 48f, armWidth, 4f),
            bottom = uv(x1, 48f, armWidth, 4f),
        )
    }

    private fun rightLegUv(layer: Boolean): BoxUv {
        val y = if (layer) 32f else 16f
        return BoxUv(
            front = uv(4f, y + 4f, 4f, 12f),
            back = uv(12f, y + 4f, 4f, 12f),
            left = uv(8f, y + 4f, 4f, 12f),
            right = uv(0f, y + 4f, 4f, 12f),
            top = uv(4f, y, 4f, 4f),
            bottom = uv(8f, y, 4f, 4f),
        )
    }

    private fun leftLegUv(layer: Boolean): BoxUv {
        val x = if (layer) 0f else 16f
        return BoxUv(
            front = uv(x + 4f, 52f, 4f, 12f),
            back = uv(x + 12f, 52f, 4f, 12f),
            left = uv(x + 8f, 52f, 4f, 12f),
            right = uv(x, 52f, 4f, 12f),
            top = uv(x + 4f, 48f, 4f, 4f),
            bottom = uv(x + 8f, 48f, 4f, 4f),
        )
    }

    private fun uv(x: Float, y: Float, width: Float, height: Float) =
        UvRect(x = x, y = y, width = width, height = height)
}
