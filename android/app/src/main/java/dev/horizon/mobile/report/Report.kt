package dev.horizon.mobile.report

import android.content.ClipData
import android.app.ActivityManager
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
            gamePid(context)?.let { pid ->
                out.putNextEntry(ZipEntry("logcat-game.txt"))
                out.write(logcat(pid))
                out.closeEntry()
            }
            addGameFiles(out, File(context.filesDir, "game"), "game/")
            addGameFiles(out, File(context.filesDir, "home"), "home/")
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

    private const val MAX_FILE_BYTES = 8L * 1024 * 1024

    /** The pid of the `:game` process, or null when it is not running. */
    private fun gamePid(context: Context): Int? = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.runningAppProcesses?.firstOrNull { it.processName == context.packageName + ":game" }?.pid
    }.getOrNull()

    /** Game logs and crash reports from [root] (the game folder or HORIZON_HOME), stored under [prefix]. */
    private fun addGameFiles(out: ZipOutputStream, root: File, prefix: String) {
        val picked = ArrayList<Pair<File, String>>()
        runCatching {
            File(root, "logs/latest.log").takeIf { it.isFile }?.let { picked += it to "logs/latest.log" }
            newest(File(root, "logs"), 3) { it.name.endsWith(".log.gz") }
                .forEach { picked += it to "logs/${it.name}" }
            newest(File(root, "crash-reports"), 5) { true }
                .forEach { picked += it to "crash-reports/${it.name}" }
        }
        for ((file, name) in picked) {
            runCatching {
                if (file.length() > MAX_FILE_BYTES) return@runCatching
                val bytes = file.readBytes()
                out.putNextEntry(ZipEntry(prefix + name))
                out.write(bytes)
                out.closeEntry()
            }
        }
    }

    private fun newest(dir: File, count: Int, accept: (File) -> Boolean): List<File> =
        dir.listFiles()?.filter { it.isFile && accept(it) }?.sortedByDescending { it.lastModified() }?.take(count)
            ?: emptyList()

    /** The log of the process [pid] only (`--pid`); any app may read its own, and the game runs as this app. */
    private fun logcat(pid: Int = Process.myPid()): ByteArray = try {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime", "--pid=$pid")
            .redirectErrorStream(true)
            .start()
        val bytes = process.inputStream.use { it.readBytes() }
        process.waitFor(5, TimeUnit.SECONDS)
        bytes
    } catch (e: Exception) {
        "logcat failed: $e\n".toByteArray()
    }
}
