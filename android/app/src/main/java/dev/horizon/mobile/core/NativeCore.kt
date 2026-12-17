package dev.horizon.mobile.core

/**
 * The Rust core, `libhorizon_mobile.so` from crates/horizon-mobile.
 *
 * Loading happens once, on first use. A device that cannot load it (a missing or wrong-ABI library) gets
 * [loadError] instead of a crash, so the screen and the report can say why.
 */
object NativeCore {
    /** Null when the library loaded; otherwise what went wrong. */
    val loadError: String? = try {
        System.loadLibrary("horizon_mobile")
        init()
        null
    } catch (e: Throwable) {
        e.message ?: e.javaClass.simpleName
    }

    /** The core's one-line description of itself, or null when it did not load. */
    fun info(): String? = if (loadError == null) coreInfo() else null

    @JvmStatic
    private external fun init()

    @JvmStatic
    private external fun coreInfo(): String?
}
