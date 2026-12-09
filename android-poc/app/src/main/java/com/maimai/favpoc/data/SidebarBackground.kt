package com.maimai.favpoc.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * 侧边栏头图：优先使用用户从相册上传的本地照片，没有则回退到内置插画。
 *
 * 自定义照片保存到应用私有目录，按时间戳命名，上传新图时删除旧图；
 * 文件名变化也能避免 Coil 复用同一路径的旧缓存。
 */
object SidebarBackground {
    /** 抽屉头图容器的宽高比，与 ProfileDrawerContent 中的 heroHeight 保持一致。 */
    const val ASPECT_RATIO = 2.05f

    private const val DIR = "sidebar"
    private const val FILE_PREFIX = "custom-background-"
    private const val FILE_SUFFIX = ".jpg"
    private const val MAX_DECODE_SIDE = 2560
    private const val MAX_OUTPUT_WIDTH = 1440
    private const val JPEG_QUALITY = 92

    private val _revision = MutableStateFlow(0)

    /** 上传 / 恢复默认后自增，用于让界面重新读取当前背景。 */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun directory(context: Context): File = File(context.filesDir, DIR)

    fun customFile(context: Context): File? = directory(context)
        .listFiles()
        ?.filter { it.isFile && it.name.startsWith(FILE_PREFIX) && it.name.endsWith(FILE_SUFFIX) }
        ?.maxByOrNull { it.name }

    fun hasCustom(context: Context): Boolean = customFile(context) != null

    /** Coil 可直接加载：本机 File 或内置 asset。 */
    fun model(context: Context): Any = customFile(context) ?: MaiAssets.SIDEBAR_HERO

    suspend fun saveFromUri(context: Context, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val directory = directory(context).apply { mkdirs() }
                val target = File(directory, "$FILE_PREFIX${System.currentTimeMillis()}$FILE_SUFFIX")
                val temp = File(directory, "${target.name}.tmp")
                val bitmap = decodeCropped(context, uri)
                try {
                    temp.outputStream().use { output ->
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                            "图片编码失败"
                        }
                    }
                } finally {
                    bitmap.recycle()
                }
                try {
                    if (target.exists()) target.delete()
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                    }
                } finally {
                    if (temp.exists()) temp.delete()
                }
                directory.listFiles()
                    ?.filter { it.isFile && it.name.startsWith(FILE_PREFIX) && it != target }
                    ?.forEach { it.delete() }
                _revision.value += 1
            }
        }

    fun clear(context: Context) {
        directory(context).listFiles()
            ?.filter { it.isFile && it.name.startsWith(FILE_PREFIX) }
            ?.forEach { it.delete() }
        _revision.value += 1
    }

    private fun decodeCropped(context: Context, uri: Uri): Bitmap {
        val decoded = ImageDecoder.decodeBitmap(
            ImageDecoder.createSource(context.contentResolver, uri),
        ) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxSide = maxOf(info.size.width, info.size.height)
            if (maxSide > MAX_DECODE_SIDE) {
                decoder.setTargetSampleSize(
                    ((maxSide + MAX_DECODE_SIDE - 1) / MAX_DECODE_SIDE).coerceAtLeast(1),
                )
            }
        }
        val cropped = centerCrop(decoded)
        if (cropped !== decoded) decoded.recycle()
        if (cropped.width <= MAX_OUTPUT_WIDTH) return cropped
        val width = MAX_OUTPUT_WIDTH
        val height = (width / ASPECT_RATIO).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, width, height, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun centerCrop(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        val currentAspect = width.toFloat() / height
        val x: Int
        val y: Int
        val cropWidth: Int
        val cropHeight: Int
        if (currentAspect > ASPECT_RATIO) {
            cropHeight = height
            cropWidth = (height * ASPECT_RATIO).roundToInt().coerceIn(1, width)
            x = (width - cropWidth) / 2
            y = 0
        } else {
            cropWidth = width
            cropHeight = (width / ASPECT_RATIO).roundToInt().coerceIn(1, height)
            x = 0
            y = (height - cropHeight) / 2
        }
        return Bitmap.createBitmap(source, x, y, cropWidth, cropHeight)
    }
}
