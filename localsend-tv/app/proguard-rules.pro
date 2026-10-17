# LocalSend TV ProGuard Rules

# Keep Moshi adapters
-keep class com.localsend.tv.data.model.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# Keep Room entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *

# Keep Hilt
-keep class dagger.hilt.** { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }

# Keep Retrofit
-keep interface com.localsend.tv.data.network.** { *; }

# Keep Kotlin coroutines
-keepnames class kotlinx.coroutines.** { *; }

# Keep ViewBinding
-keep class * implements androidx.viewbinding.ViewBinding {
    public static * inflate(...);
    public static * bind(...);
}

# Suppress warnings for BouncyCastle
-dontwarn org.bouncycastle.**

# Keep TV-specific classes
-keep class androidx.leanback.** { *; }
