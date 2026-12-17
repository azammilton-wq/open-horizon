package dev.horizon.mobile.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import dev.horizon.mobile.BuildConfig
import dev.horizon.mobile.R
import dev.horizon.mobile.core.NativeCore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The Share report zip (docs/android.md): `report.txt` with the app, core and device facts, and `logcat.txt` with
 * this process's log. Nothing else on the device is read.
 */
object Report {
    /** `horizon-mobile-report-<time>.zip`, also the name suggested when saving. */
    fun fileName(): String =
        "horizon-mobile-report-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())}.zip"

    /** Writes the zip into the cache and returns it; call off the main thread. */
    fun write(context: Context, info: DeviceInfo): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // one report at a time; older ones were already shared
        val zip = File(dir, fileName())
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            out.putNextEntry(ZipEntry("report.txt"))
            out.write(summary(info).toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("logcat.txt"))
            out.write(logcat())
            out.closeEntry()
        }
        return zip
    }

    /** The share sheet for [zip], readable by the app the person picks. */
    fun shareIntent(context: Context, zip: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", zip)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, zip.name)
            clipData = ClipData.newRawUri(zip.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(R.string.share_report_title))
    }

    private fun summary(info: DeviceInfo): String = buildString {
        val utc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        appendLine("Horizon Mobile report")
        appendLine("time: ${utc.format(Date())}")
        appendLine("app_version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("core: ${NativeCore.info() ?: "not loaded: ${NativeCore.loadError}"}")
        appendLine("fingerprint: ${Build.FINGERPRINT}")
        (info.device + info.graphics).forEach { appendLine("${it.key}: ${it.value}") }
    }

    /** This process's log only (`--pid`); any app may read its own. */
    private fun logcat(): ByteArray = try {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime", "--pid=${Process.myPid()}")
            .redirectErrorStream(true)
            .start()
        val bytes = process.inputStream.use { it.readBytes() }
        process.waitFor(5, TimeUnit.SECONDS)
        bytes
    } catch (e: Exception) {
        "logcat failed: $e\n".toByteArray()
    }
}
