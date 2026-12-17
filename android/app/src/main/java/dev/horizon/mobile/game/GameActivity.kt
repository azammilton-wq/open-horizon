package dev.horizon.mobile.game

import android.app.NativeActivity
import android.os.Bundle
import android.system.Os
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.os.Build

/**
 * Runs the game: Android's [NativeActivity] loading `libhorizon_mobile_game.so` (manifest meta-data
 * `android.app.lib_name`), whose `android_main` runs on a thread `android-activity` starts with Rust's default
 * stack size. The game's guest code needs [GAME_STACK_BYTES] on that thread, so the size goes into
 * `RUST_MIN_STACK` before the library loads. It lives in the `:game` process, so the setting touches nothing else.
 */
class GameActivity : NativeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Os.setenv("RUST_MIN_STACK", GAME_STACK_BYTES.toString(), true)
        super.onCreate(savedInstanceState)
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    companion object {
        /**
         * horizon-guest-stack's GUEST_STACK_BYTES (128 MiB) + HOST_HEADROOM (8 MiB), plus 1 MiB for the frames
         * android-activity puts below `android_main`. Virtual address space only; pages are touched as used.
         */
        const val GAME_STACK_BYTES: Long = (128L + 8L + 1L) * 1024L * 1024L
    }
}
