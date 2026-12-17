//! The native activity's entry point and what the game needs around it on Android.

use std::ffi::{CString, c_char, c_int};
use std::io::{BufRead, BufReader};
use std::os::fd::FromRawFd;

use horizon_game::AndroidApp;

const TAG: &str = "Horizon";
const ANDROID_LOG_INFO: c_int = 4;
const ANDROID_LOG_ERROR: c_int = 6;

#[link(name = "log")]
unsafe extern "C" {
    fn __android_log_write(prio: c_int, tag: *const c_char, text: *const c_char) -> c_int;
}

fn log(priority: c_int, message: &str) {
    let (Ok(tag), Ok(text)) = (CString::new(TAG), CString::new(message.replace('\0', " "))) else {
        return;
    };
    // SAFETY: both pointers are valid NUL-terminated strings that outlive the call; liblog copies them.
    unsafe {
        __android_log_write(priority, tag.as_ptr(), text.as_ptr());
    }
}

/// Sends what the game prints to stdout and stderr to logcat, a line at a time. Android drops both otherwise.
fn print_to_logcat() {
    let mut fds = [0 as c_int; 2];
    // SAFETY: `fds` has room for the two descriptors pipe writes; dup2 only replaces stdout and stderr.
    let ok = unsafe {
        libc::pipe(fds.as_mut_ptr()) == 0
            && libc::dup2(fds[1], libc::STDOUT_FILENO) >= 0
            && libc::dup2(fds[1], libc::STDERR_FILENO) >= 0
    };
    if !ok {
        log(
            ANDROID_LOG_ERROR,
            "could not send stdout and stderr to logcat",
        );
        return;
    }
    // SAFETY: fds[0] is the pipe's read end, opened above and owned by nothing else.
    let read = unsafe { std::fs::File::from_raw_fd(fds[0]) };
    let spawned = std::thread::Builder::new()
        .name("stdout to logcat".into())
        .stack_size(64 * 1024)
        .spawn(move || {
            for line in BufReader::new(read).lines() {
                match line {
                    Ok(line) => log(ANDROID_LOG_INFO, &line),
                    Err(_) => break,
                }
            }
        });
    if spawned.is_err() {
        log(ANDROID_LOG_ERROR, "could not start the stdout reader");
    }
}

/// Called by `android-activity` on the activity's main thread once the native activity starts.
#[unsafe(no_mangle)]
fn android_main(app: AndroidApp) {
    print_to_logcat();
    let Some(internal) = app.internal_data_path() else {
        log(ANDROID_LOG_ERROR, "the app has no internal data folder");
        return;
    };
    let folders = crate::Folders::under(&internal);
    for dir in [&folders.game, &folders.home] {
        if let Err(e) = std::fs::create_dir_all(dir) {
            log(
                ANDROID_LOG_ERROR,
                &format!("could not create {}: {e}", dir.display()),
            );
            return;
        }
    }
    // SAFETY: this runs before the game starts any thread that reads the environment.
    unsafe { std::env::set_var("HORIZON_HOME", &folders.home) };
    if let Err(e) = std::env::set_current_dir(&folders.game) {
        log(
            ANDROID_LOG_ERROR,
            &format!("could not enter {}: {e}", folders.game.display()),
        );
        return;
    }
    log(
        ANDROID_LOG_INFO,
        &format!("starting the game in {}", folders.game.display()),
    );
    horizon_game::set_android_app(app);
    crate::run();
    log(ANDROID_LOG_INFO, "the game ended");
}
