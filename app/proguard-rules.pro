# LocalSend Plus - R8 rules

-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Moshi codegen adapters discovered via Class.forName("<Type>JsonAdapter")
-keep class **JsonAdapter { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep @com.squareup.moshi.JsonQualifier @interface *
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# AppFunctions (Android 16+): resolved by name by the system agent framework
-keep class com.crazylabs.localsendplus.appfunctions.** { *; }
-keep class androidx.appfunctions.** { *; }
-dontwarn androidx.appfunctions.**

# Enums & Android reflection contracts
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Optional OkHttp/Okio platform integrations not shipped
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coroutines dispatchers
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Strip verbose/debug/info logs from release builds (keeps w/e for errors)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# JSch (SFTP): keep algorithm implementations resolved via Class.forName
-keep class com.jcraft.jsch.jce.** { *; }
-keep class com.jcraft.jsch.UserAuth* { *; }
-keep class * implements com.jcraft.jsch.Cipher { *; }
-keep class * implements com.jcraft.jsch.KeyExchange { *; }
-keep class * implements com.jcraft.jsch.MAC { *; }
-keep class * implements com.jcraft.jsch.Compression { *; }
-keep class * implements com.jcraft.jsch.Signature { *; }
-dontwarn com.jcraft.jsch.**
