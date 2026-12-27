package com.walkonline.app.share

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object PosterStorage {

    private val TIME_SUFFIX = DateTimeFormatter.ofPattern("HHmmss")

    /**
     * Saves the rendered poster PNG to the device's local Pictures/开疆 directory so it
     * shows up immediately in the system Gallery without requiring storage permissions on Android 10+.
     * Returns a user-friendly saved path/label on success.
     */
    fun saveToGallery(context: Context, bitmap: Bitmap, dateKey: String): Result<String> = runCatching {
        val stamp = LocalTime.now().format(TIME_SUFFIX)
        val fileName = "kaijiang_track_${dateKey}_$stamp.png"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_PICTURES}/开疆"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建相册图片条目")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "写入 PNG 失败" }
                } ?: error("无法打开输出流")

                val completed = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, completed, null, null)
            } catch (e: Throwable) {
                resolver.delete(uri, null, null)
                throw e
            }
            "已保存到相册（图片/开疆/$fileName）"
        } else {
            @Suppress("DEPRECATION")
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "开疆"
            )
            val targetDir = if (publicDir.exists() || publicDir.mkdirs()) {
                publicDir
            } else {
                File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                    "开疆"
                ).apply { mkdirs() }
            }
            val outFile = File(targetDir, fileName)
            FileOutputStream(outFile).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "写入 PNG 失败" }
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/png"), null)
            "已保存到 ${outFile.parentFile?.name ?: "相册"}/$fileName"
        }
    }

    /**
     * Writes a shareable PNG into cacheDir/exports/ (already exposed by FileProvider).
     */
    fun writeTempShareFile(context: Context, bitmap: Bitmap, dateKey: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "kaijiang_track_$dateKey.png")
        FileOutputStream(file).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "生成分享图片失败" }
        }
        return file
    }
}
