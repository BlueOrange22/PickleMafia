package com.picklemafia.app

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateCheckResult(
    val statusText: String,
    val latestTag: String? = null,
    val downloadUrl: String? = null,
    val hasUpdate: Boolean = false
)

object AppUpdater {
    private const val UPDATE_DIR_NAME = "updates"
    private const val APK_FILE_NAME = "picklemafia-latest.apk"

    private fun updateDir(context: Context): File = File(context.cacheDir, UPDATE_DIR_NAME)

    /**
     * Deletes any cached APK files left in cacheDir/updates.
     * Called automatically on app startup (including right after an update completes)
     * and before starting a fresh APK download.
     */
    fun cleanupCachedApks(context: Context): Int {
        val dir = updateDir(context)
        if (!dir.exists()) return 0
        var deletedCount = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".apk", ignoreCase = true)) {
                if (file.delete()) deletedCount++
            }
        }
        return deletedCount
    }

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()

            val request = Request.Builder()
                .url(BuildConfig.UPDATE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PickleMafia-Android/$currentVersion")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult(
                            statusText = "릴리스 확인 실패 (HTTP ${response.code}). 잠시 후 다시 시도해 주세요."
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val tag = json.optString("tag_name", "").trim()
                    val normalizedTag = tag.removePrefix("v").removePrefix("V")
                    val assets = json.optJSONArray("assets")
                    var apkUrl: String? = null
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                val candidate = asset.optString("browser_download_url", "")
                                if (candidate.isNotEmpty()) {
                                    apkUrl = candidate
                                    break
                                }
                            }
                        }
                    }

                    val hasUpdate = normalizedTag.isNotEmpty() && normalizedTag != currentVersion
                    val msg = if (hasUpdate) {
                        "새 버전($tag)이 출시되었습니다! (현재: v$currentVersion)\n아래 버튼으로 바로 설치하면 캐시 APK는 자동 삭제됩니다."
                    } else {
                        "현재 최신 버전(v$currentVersion)을 사용 중입니다. (최신 릴리스: ${tag.ifEmpty { "v$currentVersion" }})"
                    }

                    UpdateCheckResult(
                        statusText = msg,
                        latestTag = tag.ifEmpty { "v$currentVersion" },
                        downloadUrl = apkUrl,
                        hasUpdate = hasUpdate
                    )
                }
            } catch (e: Exception) {
                UpdateCheckResult(
                    statusText = "네트워크 오류: ${e.localizedMessage ?: "연결 실패"}\n인터넷 연결을 확인한 뒤 다시 눌러주세요."
                )
            }
        }

    /**
     * Downloads the APK into cacheDir/updates/picklemafia-latest.apk and reports progress (0f..1f).
     */
    suspend fun downloadApkToCache(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            cleanupCachedApks(context)
            val dir = updateDir(context).apply { mkdirs() }
            val targetFile = File(dir, APK_FILE_NAME)

            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()

            val request = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "PickleMafia-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                val body = response.body ?: return@withContext Result.failure(IllegalStateException("Empty body"))
                val totalBytes = body.contentLength()

                body.byteStream().use { input ->
                    targetFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                withContext(Dispatchers.Main) {
                                    onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }
            withContext(Dispatchers.Main) { onProgress(1f) }
            Result.success(targetFile)
        } catch (e: Exception) {
            cleanupCachedApks(context)
            Result.failure(e)
        }
    }

    /**
     * Launches Android's system package installer for the cached APK via FileProvider.
     */
    fun launchApkInstaller(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
