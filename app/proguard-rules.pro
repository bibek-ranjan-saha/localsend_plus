# LocalSend Plus - R8 rules
#
# The app is deliberately dependency-light, so these rules are short. Android
# component classes (Activity, Service, tiles, receivers, provider, the
# KSP-generated AppFunctionService) are already kept automatically because they
# are referenced from AndroidManifest.xml.

# Moshi codegen: the generated "<Type>JsonAdapter" is resolved by name at
# runtime, so its name must survive obfuscation. -keepnames (not -keep) still
# lets R8 remove genuinely unused code.
-keepnames class **JsonAdapter
-keepnames @com.squareup.moshi.JsonClass class *

# AppFunctions: the generated inventory/service classes are resolved by name.
-keep class com.crazylabs.localsendplus.appfunctions.** { *; }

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
