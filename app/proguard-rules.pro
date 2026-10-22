# LocalSend Plus - R8 rules
#
# The app is deliberately dependency-light, so these rules are short. Android
# component classes (Activity, Service, tiles, receivers, provider, the
# KSP-generated AppFunctionService) are already kept automatically because they
# are referenced from AndroidManifest.xml.

# Keep every app class.
#
# R8 full mode is enabled (android.enableR8.fullMode=true) and several parts of
# the app are reached by name at runtime rather than by a static reference:
#   * Moshi codegen adapters (DeviceInfoJsonAdapter, ...)
#   * KSP-generated AppFunctions service + serializable result types
#   * Android components declared in AndroidManifest.xml
# Keeping the app's own package guarantees nothing in the app is stripped or
# renamed. Third-party libraries can still be shrunk/optimised normally.
-keep class com.crazylabs.localsendplus.** { *; }

# Keep annotations, generic signatures and inner-class metadata. Moshi reads
# @JsonClass at runtime, and AppFunctions/Kotlin libraries inspect signatures.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# ---------------------------------------------------------------------------
# Moshi
# ---------------------------------------------------------------------------

# Generated "<Type>JsonAdapter" classes are discovered at runtime with
# Class.forName("<Type>" + "JsonAdapter"). Nothing in the bytecode statically
# references them, so R8 treats them as unused and removes them unless they are
# kept. -keepnames is NOT enough: it only prevents renaming, it does not stop
# shrinking. Keep the whole class (constructors, fields and methods) because
# Moshi instantiates and calls it reflectively.
-keep class **JsonAdapter { *; }

# Keep the @JsonClass annotation and all annotated model classes, including any
# model added outside the app package in the future.
-keep @com.squareup.moshi.JsonClass class * { *; }

# Moshi's documented rules for reflection-based serialization (e.g. if a
# KotlinJsonAdapterFactory or a hand-written adapter is added later).
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep @com.squareup.moshi.JsonQualifier @interface *
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# ---------------------------------------------------------------------------
# AppFunctions (Android 16+)
# ---------------------------------------------------------------------------
# The KSP-generated service is declared in the manifest, but the framework and
# the generated inventory also resolve function/result classes by name.
-keep class com.crazylabs.localsendplus.appfunctions.** { *; }
-keep class androidx.appfunctions.** { *; }
-dontwarn androidx.appfunctions.**

# ---------------------------------------------------------------------------
# General reflection-safe defaults
# ---------------------------------------------------------------------------

# Enums looked up with Enum.valueOf / values().
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Classes with native methods (JNI resolves these by name).
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Parcelable CREATOR fields are read reflectively by the framework.
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# OkHttp / Okio ship their own consumer rules; silence the optional deps they
# reference but we do not use (e.g. Conscrypt, BouncyCastle).
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Strip verbose/debug logging from release builds (keeps w/e for real errors).
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# ---------------------------------------------------------------------------
# JSch (SFTP)
# ---------------------------------------------------------------------------
# JSch resolves crypto, key-exchange and MAC implementations by class name at
# runtime. Keep the library so R8 cannot strip those implementations.
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

