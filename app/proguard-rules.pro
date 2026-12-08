# Apex Mail R8 / ProGuard Configuration
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Moshi & Retrofit API models
-keep class com.example.apexmail.providers.gmail.** { *; }
-keep class com.example.apexmail.providers.microsoft.** { *; }
-keep class com.example.apexmail.core.security.OAuthTokenResponse { *; }
-keep class com.example.apexmail.core.backup.** { *; }

# Keep Room entities & generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Strip debug logging in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
