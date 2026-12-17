# The Rust core binds to dev.horizon.mobile.core.NativeCore by JNI symbol name, so the class and its native
# methods keep their names (the default rules keep native method names; this keeps the class too).
-keep class dev.horizon.mobile.core.NativeCore { *; }
