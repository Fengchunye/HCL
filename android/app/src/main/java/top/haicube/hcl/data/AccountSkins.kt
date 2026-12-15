package top.haicube.hcl.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import top.haicube.hcl.R

class SkinImportException(message: String) : Exception(message)

data class AvatarExportResult(
    val success: Boolean,
    val message: String,
)

/**
 * Loads, validates and crops Minecraft skin textures for account avatars.
 *
 * Standard skin coordinates:
 *  - base front face: 8×8 at (8, 8)
 *  - hat / outer layer: 8×8 at (40, 8) for 64×64 (and scaled 128×128/256×256) skins
 *  - legacy 64×32 (and scaled 128×64/256×128) skins have no outer layer
 * Coordinates are multiplied by width/64 for HD skins. The outer layer is first drawn half a
 * texture pixel larger on every side, so its hair/shell pixels remain visible (with their
 * transparent cut-outs preserved) without shrinking the face too much; the base face and then
 * the regular outer layer are composited over the center. Everything is nearest-neighbour
 * upscaled to 64×64.
 *
 * Default 64×64 Steve/Alex textures are the PCL Steve.png / Alex.png assets (PCL credit is in
 * the README), stored in res/drawable-nodpi as hcl_skin_steve.png / hcl_skin_alex.png.
 */
object AccountSkins {
    private const val SKIN_DIR_NAME = "account-skins"
    private const val FACE_DIR_NAME = "account-faces"
    private const val MAX_SKIN_BYTES = 4 * 1024 * 1024
    private const val FACE_SIZE = 64
    private const val MAX_HD_SCALE = 4
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )
    private val SAFE_SKIN_FILE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,119}\\.png$")
    private val UNSAFE_TOKEN_CHARS = Regex("[^A-Za-z0-9_-]")
    private val memoryCache = LruCache<String, Bitmap>(64)

    fun defaultSkinRes(variant: SkinVariant): Int = when (variant) {
        SkinVariant.STEVE -> R.drawable.hcl_skin_steve
        SkinVariant.ALEX -> R.drawable.hcl_skin_alex
    }

    fun isSafeSkinFileName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        if (name.contains("..") || name.contains('/') || name.contains('\\')) return false
        return SAFE_SKIN_FILE_NAME.matches(name)
    }

    /**
     * Extracts the head face. When the outer layer has opaque pixels on its perimeter, its
     * enlarged silhouette is drawn behind the face so the hollow outer hair stays visible.
     */
    fun cropFace(skin: Bitmap): Bitmap? {
        val scale = scaleFactor(skin.width, skin.height) ?: return null
        val hasOuterLayer = skin.height >= 64 * scale
        val faceSide = 8 * scale
        val paint = Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }
        val baseFace = Bitmap.createBitmap(faceSide, faceSide, Bitmap.Config.ARGB_8888)
        Canvas(baseFace).drawBitmap(
            skin,
            Rect(8 * scale, 8 * scale, 16 * scale, 16 * scale),
            Rect(0, 0, faceSide, faceSide),
            paint,
        )
        val outerFace = if (hasOuterLayer) {
            Bitmap.createBitmap(faceSide, faceSide, Bitmap.Config.ARGB_8888).also { bitmap ->
                Canvas(bitmap).drawBitmap(
                    skin,
                    Rect(40 * scale, 8 * scale, 48 * scale, 16 * scale),
                    Rect(0, 0, faceSide, faceSide),
                    paint,
                )
            }
        } else {
            null
        }
        val face = Bitmap.createBitmap(faceSide, faceSide, Bitmap.Config.ARGB_8888)
        val faceCanvas = Canvas(face)
        faceCanvas.drawBitmap(baseFace, 0f, 0f, paint)
        if (outerFace != null) {
            faceCanvas.drawBitmap(outerFace, 0f, 0f, paint)
        }
        if (outerFace != null && hasOpaqueBorder(outerFace)) {
            val enlargedSide = FACE_SIZE * 9 / 8
            val border = (enlargedSide - FACE_SIZE) / 2
            val enlarged = Bitmap.createBitmap(enlargedSide, enlargedSide, Bitmap.Config.ARGB_8888)
            val enlargedCanvas = Canvas(enlarged)
            enlargedCanvas.drawBitmap(
                Bitmap.createScaledBitmap(outerFace, enlargedSide, enlargedSide, false),
                0f,
                0f,
                paint,
            )
            enlargedCanvas.drawBitmap(
                Bitmap.createScaledBitmap(face, FACE_SIZE, FACE_SIZE, false),
                border.toFloat(),
                border.toFloat(),
                paint,
            )
            return Bitmap.createScaledBitmap(enlarged, FACE_SIZE, FACE_SIZE, false)
        }
        return Bitmap.createScaledBitmap(face, FACE_SIZE, FACE_SIZE, false)
    }

    private fun hasOpaqueBorder(face: Bitmap): Boolean {
        val width = face.width
        val height = face.height
        for (x in 0 until width) {
            if (Color.alpha(face.getPixel(x, 0)) != 0) return true
            if (Color.alpha(face.getPixel(x, height - 1)) != 0) return true
        }
        for (y in 0 until height) {
            if (Color.alpha(face.getPixel(0, y)) != 0) return true
            if (Color.alpha(face.getPixel(width - 1, y)) != 0) return true
        }
        return false
    }

    /**
     * Validates a PNG picked by the user, stores it under app-private storage with a safe unique
     * file name, derives and caches its face, and returns the new skin file name.
     */
    fun importSkin(context: Context, accountId: String, uri: Uri): String {
        val appContext = context.applicationContext
        return importSkinBytes(appContext, accountId, readSkinBytes(appContext, uri))
    }

    /**
     * Stores a skin downloaded from the account's Microsoft profile. It goes
     * through exactly the same PNG, size, dimension and face-cache validation as
     * a file picked by the user.
     */
    fun importSkinBytes(context: Context, accountId: String, bytes: ByteArray): String {
        val appContext = context.applicationContext
        if (bytes.size > MAX_SKIN_BYTES) {
            throw SkinImportException("皮肤文件过大（最大 4 MB）")
        }
        if (!hasPngSignature(bytes)) {
            throw SkinImportException("只支持 PNG 格式的 Minecraft 皮肤文件")
        }
        val skin = decodeSkin(bytes)
        val face = cropFace(skin) ?: throw SkinImportException(dimensionMessage(skin.width, skin.height))
        val fileName = newSkinFileName(accountId)
        val directory = File(appContext.filesDir, SKIN_DIR_NAME)
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw SkinImportException("无法创建皮肤存储目录")
        }
        val target = File(directory, fileName)
        val temporary = File(directory, "$fileName.tmp")
        try {
            FileOutputStream(temporary).use { output -> output.write(bytes) }
            if (target.exists()) target.delete()
            if (!temporary.renameTo(target)) throw IOException("无法写入皮肤文件")
        } catch (error: IOException) {
            temporary.delete()
            throw SkinImportException("无法保存皮肤文件：${error.message ?: "存储空间不足"}")
        }
        writeFaceCache(faceCacheFile(appContext, fileName), face)
        memoryCache.put(customKey(fileName), face)
        return fileName
    }

    /**
     * Returns the cached/derived 64×64 face for [skinFile], falling back to the account's
     * default Steve/Alex face when there is no usable custom skin.
     */
    fun loadFace(context: Context, skinFile: String?, variant: SkinVariant): Bitmap? {
        val appContext = context.applicationContext
        if (!skinFile.isNullOrBlank() && isSafeSkinFileName(skinFile)) {
            val key = customKey(skinFile)
            memoryCache.get(key)?.let { return it }
            val faceCache = faceCacheFile(appContext, skinFile)
            if (faceCache.isFile) {
                val cached = decodeFaceFile(faceCache)
                if (cached != null) {
                    memoryCache.put(key, cached)
                    return cached
                }
            }
            val skin = decodeSkinFile(File(File(appContext.filesDir, SKIN_DIR_NAME), skinFile))
            val face = skin?.let(::cropFace)
            if (face != null) {
                memoryCache.put(key, face)
                writeFaceCache(faceCache, face)
                return face
            }
        }
        return loadDefaultFace(appContext, variant)
    }

    /** Synchronous memory-cache lookup, used as the initial value while a face loads. */
    fun peekFace(skinFile: String?, variant: SkinVariant): Bitmap? {
        val key = if (!skinFile.isNullOrBlank() && isSafeSkinFileName(skinFile)) {
            customKey(skinFile)
        } else {
            defaultKey(variant)
        }
        return memoryCache.get(key)
    }

    /** Deletes a custom skin file and its cached face. */
    fun deleteSkinFile(context: Context, skinFile: String?) {
        if (!isSafeSkinFileName(skinFile)) return
        val name = skinFile ?: return
        val appContext = context.applicationContext
        runCatching { File(File(appContext.filesDir, SKIN_DIR_NAME), name).delete() }
        runCatching { faceCacheFile(appContext, name).delete() }
        memoryCache.remove(customKey(name))
    }

    /**
     * Writes the cropped 64×64 face PNG to Downloads/HCL (MediaStore on Android 10+; app-specific
     * external Downloads on older versions). Returns a user-facing location message.
     */
    fun exportFace(context: Context, accountName: String, skinFile: String?, variant: SkinVariant): String {
        val face = loadFace(context, skinFile, variant) ?: throw SkinImportException("无法生成头像图片")
        val appContext = context.applicationContext
        val baseName = accountName.replace(UNSAFE_TOKEN_CHARS, "_").take(24).ifEmpty { "account" }
        val fileName = "hcl-avatar-$baseName.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/HCL")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            var uri: Uri? = null
            try {
                uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw SkinImportException("无法在系统下载目录创建文件")
                resolver.openOutputStream(uri)?.use { output ->
                    if (!face.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw IOException("无法写入头像图片")
                    }
                } ?: throw IOException("无法写入系统下载目录")
                val completed = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, completed, null, null)
                return "已导出头像：下载/HCL/$fileName"
            } catch (error: Exception) {
                uri?.let { runCatching { resolver.delete(it, null, null) } }
                if (error is SkinImportException) throw error
                throw SkinImportException("导出头像失败：${error.message ?: "未知错误"}")
            }
        }
        if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
            throw SkinImportException("外部存储不可用，无法导出头像")
        }
        val base = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(appContext.filesDir, "downloads")
        val directory = File(base, "HCL").also { it.mkdirs() }
        val target = File(directory, fileName)
        return try {
            FileOutputStream(target).use { output ->
                if (!face.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw IOException("无法写入头像图片")
                }
            }
            "已导出头像：${target.absolutePath}"
        } catch (error: IOException) {
            throw SkinImportException("导出头像失败：${error.message ?: "未知错误"}")
        }
    }

    private fun loadDefaultFace(context: Context, variant: SkinVariant): Bitmap? {
        val key = defaultKey(variant)
        memoryCache.get(key)?.let { return it }
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val skin = BitmapFactory.decodeResource(context.resources, defaultSkinRes(variant), options)
            ?: return null
        val face = cropFace(skin) ?: return null
        memoryCache.put(key, face)
        return face
    }

    private fun readSkinBytes(context: Context, uri: Uri): ByteArray {
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw SkinImportException("无法读取所选文件")
            input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_SKIN_BYTES) {
                        throw SkinImportException("皮肤文件过大（最大 4 MB）")
                    }
                    output.write(buffer, 0, count)
                }
                return output.toByteArray()
            }
        } catch (error: SkinImportException) {
            throw error
        } catch (error: IOException) {
            throw SkinImportException("无法读取所选文件：${error.message ?: "IO 错误"}")
        } catch (error: SecurityException) {
            throw SkinImportException("没有权限读取所选文件")
        }
    }

    private fun decodeSkin(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw SkinImportException("PNG 文件损坏或无法解析")
        }
        if (scaleFactor(bounds.outWidth, bounds.outHeight) == null) {
            throw SkinImportException(dimensionMessage(bounds.outWidth, bounds.outHeight))
        }
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw SkinImportException("PNG 文件损坏或无法解析")
        if (scaleFactor(bitmap.width, bitmap.height) == null) {
            throw SkinImportException(dimensionMessage(bitmap.width, bitmap.height))
        }
        return bitmap
    }

    private fun decodeSkinFile(file: File): Bitmap? {
        if (!file.isFile) return null
        return runCatching {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }.getOrNull()
    }

    private fun decodeFaceFile(file: File): Bitmap? {
        val bitmap = runCatching {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }.getOrNull() ?: return null
        if (bitmap.width != FACE_SIZE || bitmap.height != FACE_SIZE) return null
        return bitmap
    }

    private fun writeFaceCache(file: File, face: Bitmap) {
        runCatching {
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { output ->
                face.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
        }
    }

    private fun scaleFactor(width: Int, height: Int): Int? {
        if (width <= 0 || height <= 0 || width % 64 != 0) return null
        val scale = width / 64
        if (scale !in 1..MAX_HD_SCALE) return null
        if (height != 64 * scale && height != 32 * scale) return null
        return scale
    }

    private fun hasPngSignature(bytes: ByteArray): Boolean {
        if (bytes.size < PNG_SIGNATURE.size) return false
        for (index in PNG_SIGNATURE.indices) {
            if (bytes[index] != PNG_SIGNATURE[index]) return false
        }
        return true
    }

    private fun dimensionMessage(width: Int, height: Int): String {
        return "皮肤尺寸无效（${width}×${height}）：支持 64×64、64×32 及 128/256 等高清倍数"
    }

    private fun newSkinFileName(accountId: String): String {
        val token = accountId.replace(UNSAFE_TOKEN_CHARS, "_").take(64).ifEmpty { "account" }
        val accountHash = UUID.nameUUIDFromBytes("HclAccountFile:$accountId".toByteArray(Charsets.UTF_8))
            .toString()
            .replace("-", "")
            .take(8)
        val unique = UUID.randomUUID().toString().replace("-", "").take(8)
        return "skin-$token-$accountHash-$unique.png"
    }

    private fun customKey(skinFile: String): String = "skin:$skinFile"

    private fun defaultKey(variant: SkinVariant): String = "default:${variant.storageValue}"

    private fun faceCacheFile(context: Context, skinFile: String): File {
        // Keep the whole (already safe) skin file name so the cached face stays unique for
        // every imported skin and a replaced avatar can never show a stale cached face. The
        // version prefix invalidates faces cached before the outer-hair silhouette rendering.
        return File(File(context.cacheDir, FACE_DIR_NAME), "face-v3-$skinFile")
    }
}
