package dev.horizon.mobile.report

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.os.StatFs
import android.view.Display
import androidx.annotation.StringRes
import dev.horizon.mobile.R
import java.io.File
import java.util.Locale

/** One fact about the device: a stable English [key] for reports and a translated [label] for the screen. */
data class Fact(val key: String, @StringRes val label: Int, val value: String)

data class DeviceInfo(val device: List<Fact>, val graphics: List<Fact>) {
    companion object {
        /** Reads everything; call it off the main thread (the GPU probe makes a short-lived EGL context). */
        fun read(context: Context): DeviceInfo = DeviceInfo(device(context), graphics(context))
    }
}

private fun Context.yesNo(value: Boolean) = getString(if (value) R.string.value_yes else R.string.value_no)

private fun device(context: Context): List<Fact> {
    val am = context.getSystemService(ActivityManager::class.java)
    val memory = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val gb = { bytes: Long -> context.getString(R.string.value_gb, bytes / 1_073_741_824.0) }
    val chip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}"
    } else {
        Build.HARDWARE
    }
    return listOf(
        Fact("model", R.string.label_model, "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})"),
        Fact(
            "android", R.string.label_android,
            context.getString(R.string.value_android, Build.VERSION.RELEASE, Build.VERSION.SDK_INT),
        ),
        Fact("chip", R.string.label_chip, chip),
        Fact("cpu", R.string.label_cpu, cpuClusters()),
        Fact("abis", R.string.label_abi, Build.SUPPORTED_ABIS.joinToString(", ")),
        Fact("ram", R.string.label_ram, gb(memory.totalMem)),
        Fact("storage", R.string.label_storage, gb(StatFs(context.filesDir.path).availableBytes)),
        Fact("screen", R.string.label_screen, screen(context)),
        Fact("google_services", R.string.label_gms, context.yesNo(hasGoogleServices(context))),
    )
}

/** Core count grouped by top clock, which shows big and little clusters: "8 (4 × 2.20 GHz, 4 × 1.70 GHz)". */
private fun cpuClusters(): String {
    val cores = Runtime.getRuntime().availableProcessors()
    val clocks = (0 until cores).mapNotNull { i ->
        runCatching {
            File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
        }.getOrNull()
    }
    if (clocks.isEmpty()) return cores.toString()
    val groups = clocks.groupingBy { it }.eachCount().toSortedMap(compareByDescending { it })
    val text = groups.entries.joinToString(", ") { (khz, n) ->
        String.format(Locale.ROOT, "%d × %.2f GHz", n, khz / 1_000_000.0)
    }
    return "$cores ($text)"
}

private fun screen(context: Context): String {
    val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        ?: return context.getString(R.string.value_unknown)
    val mode = display.mode
    val maxHz = display.supportedModes.maxOf { it.refreshRate }
    return context.getString(R.string.value_screen, mode.physicalWidth, mode.physicalHeight, maxHz.toInt())
}

private fun hasGoogleServices(context: Context): Boolean = try {
    context.packageManager.getPackageInfo("com.google.android.gms", 0)
    true
} catch (_: PackageManager.NameNotFoundException) {
    false
}

private fun graphics(context: Context): List<Fact> {
    val am = context.getSystemService(ActivityManager::class.java)
    val gl = probeGl()
    val unknown = context.getString(R.string.value_unknown)
    return listOf(
        Fact("gpu", R.string.label_gpu, gl?.renderer ?: unknown),
        Fact("gpu_vendor", R.string.label_gpu_vendor, gl?.vendor ?: unknown),
        Fact("gles", R.string.label_gles, gl?.version ?: am.deviceConfigurationInfo.glEsVersion),
        Fact("vulkan", R.string.label_vulkan, vulkan(context) ?: context.getString(R.string.value_none)),
    )
}

/** The Vulkan version the device declares, from PackageManager's hardware feature (no Vulkan instance needed). */
private fun vulkan(context: Context): String? {
    val features = context.packageManager.systemAvailableFeatures
    val version = features.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version
        ?: return null
    val level = features.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }?.version
    val text = "${version ushr 22}.${(version ushr 12) and 0x3ff}.${version and 0xfff}"
    return if (level != null) "$text (level $level)" else text
}

private class GlStrings(val renderer: String, val vendor: String, val version: String)

/** GPU name and driver version: they come only from a live GL context, so make a 1×1 offscreen one and drop it. */
private fun probeGl(): GlStrings? {
    val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    if (display == EGL14.EGL_NO_DISPLAY) return null
    val version = IntArray(2)
    if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
    // No eglTerminate: the app's own UI renderer shares this display, and terminating it would break drawing.
    run {
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val attributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] == 0) return null
        val config = configs[0]
        val context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) return null
        val surface = EGL14.eglCreatePbufferSurface(
            display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        try {
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            return GlStrings(
                GLES20.glGetString(GLES20.GL_RENDERER).orEmpty(),
                GLES20.glGetString(GLES20.GL_VENDOR).orEmpty(),
                GLES20.glGetString(GLES20.GL_VERSION).orEmpty(),
            )
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
        }
    }
}
