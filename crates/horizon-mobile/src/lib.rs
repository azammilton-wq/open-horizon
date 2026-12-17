//! Horizon Mobile's native core, loaded by the Android app as `libhorizon_mobile.so`.
//!
//! Phase 1 proves the path from Kotlin to Rust: the app loads this library, logs through Android's log, and shows
//! [`core_info`]. The game's entry point joins it in Phase 2 ([docs/android.md](../../../docs/android.md)).

#[cfg(target_os = "android")]
mod android;

/// One line naming this build of the core: version, the commit CI built it from, CPU and build profile.
pub fn core_info() -> String {
    let commit = option_env!("HORIZON_MOBILE_COMMIT").map_or("local", |c| &c[..c.len().min(10)]);
    let profile = if cfg!(debug_assertions) {
        "debug"
    } else {
        "release"
    };
    format!(
        "horizon-mobile {} ({commit}, {}-{}, {profile})",
        env!("CARGO_PKG_VERSION"),
        std::env::consts::ARCH,
        std::env::consts::OS,
    )
}
