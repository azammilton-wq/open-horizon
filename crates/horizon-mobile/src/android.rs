//! The JNI side: functions `dev.horizon.mobile.core.NativeCore` declares as `external`.

use std::ffi::{CString, c_char, c_int};
use std::panic::{AssertUnwindSafe, catch_unwind};

use jni::JNIEnv;
use jni::objects::JClass;
use jni::sys::jstring;

const TAG: &str = "HorizonCore";
const ANDROID_LOG_INFO: c_int = 4;
const ANDROID_LOG_ERROR: c_int = 6;

#[link(name = "log")]
unsafe extern "C" {
    fn __android_log_write(prio: c_int, tag: *const c_char, text: *const c_char) -> c_int;
}

/// Writes one line to logcat, where the app's Share report collects it.
pub(crate) fn log(priority: c_int, message: &str) {
    let (Ok(tag), Ok(text)) = (CString::new(TAG), CString::new(message.replace('\0', " "))) else {
        return;
    };
    // SAFETY: both pointers are valid NUL-terminated strings that outlive the call; liblog copies them.
    unsafe {
        __android_log_write(priority, tag.as_ptr(), text.as_ptr());
    }
}

fn install_panic_hook() {
    std::panic::set_hook(Box::new(|info| {
        log(ANDROID_LOG_ERROR, &format!("panic: {info}"))
    }));
}

/// `NativeCore.init()`: called once after `System.loadLibrary`, so panics reach logcat instead of vanishing.
#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_horizon_mobile_core_NativeCore_init(_env: JNIEnv, _class: JClass) {
    install_panic_hook();
    log(ANDROID_LOG_INFO, &format!("loaded {}", crate::core_info()));
}

/// `NativeCore.coreInfo(): String`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_horizon_mobile_core_NativeCore_coreInfo(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    // A panic must not unwind into the JVM; on failure Kotlin receives null and shows that the core is missing.
    catch_unwind(AssertUnwindSafe(|| {
        env.new_string(crate::core_info())
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }))
    .unwrap_or(std::ptr::null_mut())
}
