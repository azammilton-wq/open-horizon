//! Horizon Mobile's game library, loaded by the app's game activity as `libhorizon_mobile_game.so`.
//!
//! Android's native activity (`android-activity`, through winit) calls [`android_main`] on a thread of its own, and
//! the game runs there: winit's event loop must run on the thread that owns the activity's looper. The activity
//! sets `RUST_MIN_STACK` before it loads this library, so that thread has the stack the guest needs
//! (`horizon-guest-stack`). See [docs/android.md](../../../docs/android.md).

#[cfg(target_os = "android")]
mod android;

/// The folders one install of the app keeps the game in, under the app's internal storage.
pub struct Folders {
    /// The game folder: the working directory, holding `options.txt`, saves and `.local/` game files.
    pub game: std::path::PathBuf,
    /// `HORIZON_HOME`: logs, crash reports and caches.
    pub home: std::path::PathBuf,
}

impl Folders {
    /// The folders under the app's internal data folder (`Context.getFilesDir()`).
    pub fn under(internal: &std::path::Path) -> Self {
        Self {
            game: internal.join("game"),
            home: internal.join("home"),
        }
    }
}

/// Registers Horizon's parts and runs the game until it ends.
pub fn run() {
    horizon_official::register();
    horizon_game::main();
}
