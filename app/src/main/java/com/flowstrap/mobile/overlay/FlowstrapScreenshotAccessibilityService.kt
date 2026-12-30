package com.flowstrap.mobile.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.flowstrap.mobile.data.real.SCREENSHOT_FILENAME_REGEX
import com.flowstrap.mobile.domain.model.OpResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Minimal AccessibilityService used exclusively to execute `takeScreenshot()` when the user taps
 * the screenshot action inside the floating game overlay without Root or Shizuku.
 * Does not request window content retrieval or listen to accessibility events.
 */
class FlowstrapScreenshotAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        activeInstance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        activeInstance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        @Volatile
        private var activeInstance: FlowstrapScreenshotAccessibilityService? = null

        fun isEnabled(context: Context): Boolean {
            if (activeInstance != null) return true
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            val fullName = "${context.packageName}/${FlowstrapScreenshotAccessibilityService::class.java.name}"
            val shortName = "${context.packageName}/.overlay.FlowstrapScreenshotAccessibilityService"
            return enabled.split(':').any { it.equals(fullName, true) || it.equals(shortName, true) }
        }

        suspend fun captureToGallery(context: Context, fileName: String): OpResult {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                return OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_3f62d9, "系统低于 Android 11，无障碍截图不可用，请改用 Shizuku 或 ADB"))
            }
            if (!SCREENSHOT_FILENAME_REGEX.matches(fileName)) {
                return OpResult(false, AppStrings.get(R.string.data_helper_e75ad5, "无效的截图文件名"))
            }
            val svc = activeInstance
                ?: return OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_a31d4c, "无障碍截图服务未开启，请在叠加层设置中按引导开启"))

            val resultDeferred = CompletableDeferred<OpResult>()
            runCatching {
                svc.takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    svc.mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hwBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            var hwBitmap: Bitmap? = null
                            var softBitmap: Bitmap? = null
                            try {
                                hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                                if (hwBitmap == null) {
                                    resultDeferred.complete(OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_e6604c, "无障碍截屏失败：无法读取画面缓冲")))
                                    return
                                }
                                softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                if (softBitmap == null) {
                                    resultDeferred.complete(OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_7a6482, "无障碍截屏失败：图像转换失败")))
                                    return
                                }
                                val saved = savePngToMediaStore(context, fileName, softBitmap)
                                resultDeferred.complete(saved)
                            } catch (e: Exception) {
                                resultDeferred.complete(
                                    OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_d54e64, "截图保存失败：${e.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")}", e.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")))
                                )
                            } finally {
                                runCatching { softBitmap?.recycle() }
                                runCatching { hwBitmap?.recycle() }
                                runCatching { hwBuffer.close() }
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            val msg = when (errorCode) {
                                ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> AppStrings.get(R.string.ovl_screenshotaccessibilityservice_c46e03, "截图过于频繁，请稍后再试")
                                ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> AppStrings.get(R.string.ovl_screenshotaccessibilityservice_b9289c, "当前画面受系统安全限制，无法截屏")
                                else -> AppStrings.get(R.string.ovl_screenshotaccessibilityservice_61b041, "无障碍截屏失败（$errorCode）", errorCode)
                            }
                            resultDeferred.complete(OpResult(false, msg))
                        }
                    }
                )
            }.onFailure { e ->
                return OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_43f4b2, "无障碍截屏异常：${e.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")}", e.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")))
            }

            return withContext(Dispatchers.IO) {
                withTimeoutOrNull(6000L) { resultDeferred.await() }
                    ?: OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_767db8, "无障碍截屏超时，请重试"))
            }
        }

        private fun savePngToMediaStore(context: Context, fileName: String, bitmap: Bitmap): OpResult {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Flowstrap")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_23195f, "无法创建相册截图文件"))
            return try {
                val out = resolver.openOutputStream(uri)
                    ?: error(AppStrings.get(R.string.ovl_screenshotaccessibilityservice_850abd, "无法写入相册截图文件"))
                out.use { stream ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) { AppStrings.get(R.string.ovl_screenshotaccessibilityservice_155ec4, "PNG 编码失败") }
                }
                val finish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, finish, null, null)
                OpResult(true, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_8a5922, "已保存至 Pictures/Flowstrap/$fileName（免 Root 无障碍）", fileName))
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                OpResult(false, AppStrings.get(R.string.ovl_screenshotaccessibilityservice_d54e64, "截图保存失败：${e.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")}", e.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")))
            }
        }
    }
}
