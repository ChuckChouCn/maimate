package com.maimai.favpoc.platform

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.security.KeyChain
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.maimai.favpoc.CertManager
import com.maimai.favpoc.LogBus
import com.maimai.favpoc.WahlapVpnService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Preflight(
    val caInstalled: Boolean,
    val vpnPrepared: Boolean,
    val wechatInstalled: Boolean,
    val notificationsGranted: Boolean,
    val batteryOptimized: Boolean,
    val otherVpnActive: Boolean,
)

data class AppInfo(
    val versionName: String,
    val versionCode: Long,
    val device: String,
)

object PlatformActions {

    fun emptyPreflight() = Preflight(
        caInstalled = false,
        vpnPrepared = false,
        wechatInstalled = false,
        notificationsGranted = false,
        batteryOptimized = false,
        otherVpnActive = false,
    )

    fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    fun preflight(context: Context): Preflight {
        val caInstalled = try {
            CertManager(context).isCaInstalled()
        } catch (_: Exception) {
            false
        }
        val otherVpnActive = try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val anyVpn = cm.allNetworks.any { network ->
                cm.getNetworkCapabilities(network)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
            anyVpn && !LogBus.vpnRunning.get()
        } catch (_: Exception) {
            false
        }
        // 只读检查 VPN 授权状态，绝对不能在 preflight 里调用 VpnService.prepare(context)，
        // 否则只要本应用之前曾获过 VPN 授权，进入 App 时系统就会直接断开用户当前的梯子/代理。
        val vpnPrepared = try {
            val appOps = context.getSystemService(AppOpsManager::class.java)
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    "android:activate_vpn",
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                appOps.checkOpNoThrow(
                    "android:activate_vpn",
                    Process.myUid(),
                    context.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
        val wechatInstalled = try {
            context.packageManager.getPackageInfo("com.tencent.mm", 0)
            true
        } catch (_: Exception) {
            false
        }
        val notificationsGranted =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        val batteryOptimized = try {
            context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
        return Preflight(
            caInstalled = caInstalled,
            vpnPrepared = vpnPrepared,
            wechatInstalled = wechatInstalled,
            notificationsGranted = notificationsGranted,
            batteryOptimized = batteryOptimized,
            otherVpnActive = otherVpnActive,
        )
    }

    fun installCa(activity: Activity): String {
        return try {
            val manager = CertManager(activity)
            val path = manager.exportCaToDownloads()
            val ca = manager.ensureCa()
            val intent = KeyChain.createInstallIntent().apply {
                putExtra(KeyChain.EXTRA_NAME, "mai搭子 Local CA")
                putExtra(KeyChain.EXTRA_CERTIFICATE, ca.cert.encoded)
            }
            activity.runOnUiThread {
                try {
                    activity.startActivity(intent)
                } catch (_: Exception) {
                }
            }
            "证书已导出：$path"
        } catch (e: Exception) {
            "安装证书失败: ${e.message}"
        }
    }

    fun openWeChat(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage("com.tencent.mm")
        return if (intent != null) {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } else {
            false
        }
    }

    fun openWeChatAppInfo(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:com.tencent.mm"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }

    fun requestBatteryOptimization(activity: Activity) {
        try {
            activity.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${activity.packageName}"),
                ),
            )
        } catch (_: Exception) {
            try {
                activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    fun exportLogs(context: Context): String {
        try {
            val hevFile = WahlapVpnService.hevLogFile(context)
            val hev = if (hevFile.exists()) {
                try {
                    hevFile.readText(Charsets.UTF_8).takeLast(30000)
                } catch (_: Exception) {
                    ""
                }
            } else {
                ""
            }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val content = buildString {
                appendLine("mai搭子 sync logs")
                appendLine("generated: $timestamp")
                appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}")
                appendLine("---- app log ----")
                appendLine(LogBus.getHistory().joinToString("\n"))
                appendLine("---- hev log (tail) ----")
                append(hev)
            }
            return saveTextToDownloads(
                context,
                "maidazi-logs-$timestamp.txt",
                "text/plain",
                content,
            )
        } catch (e: Exception) {
            return "导出日志失败: ${e.message}"
        }
    }

    fun saveTextToDownloads(
        context: Context,
        fileName: String,
        mime: String,
        content: String,
    ): String {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/mai搭子")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = context.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("无法创建下载文件")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("无法写入下载文件")
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
        return "下载/mai搭子/$fileName"
    }

    fun saveBitmapToPictures(
        context: Context,
        fileName: String,
        bitmap: Bitmap,
    ): Pair<Uri, String> {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/mai搭子")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = context.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("无法创建相册图片")
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG 编码失败")
                }
            } ?: throw IllegalStateException("无法写入相册图片")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return uri to "Pictures/mai搭子/$fileName"
        } catch (e: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            throw e
        }
    }

    fun shareImage(context: Context, uri: Uri, title: String = "我的 mai搭子 B50") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun appInfo(context: Context): AppInfo {
        var versionName = "0.3.0"
        var versionCode = 3L
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            versionName = info.versionName ?: versionName
            versionCode = if (Build.VERSION.SDK_INT >= 28) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Exception) {
        }
        return AppInfo(
            versionName = versionName,
            versionCode = versionCode,
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }
}
