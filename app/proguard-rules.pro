# ---- Remote Hub release rules (R8 is enabled for release builds) ----

# Readable crash stack traces in Play Console, original file names hidden.
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Moshi: saved TVs are stored as JSON (reflection + generated adapters).
-keep class kotlin.Metadata { *; }
-keep class com.example.model.** { *; }
-keep class com.example.data.prefs.UserPreferences { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers class * {
    @com.squareup.moshi.FromJson *;
    @com.squareup.moshi.ToJson *;
}

# OkHttp / Okio (TV WebSocket + HTTP control)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Remove debug logging from release builds (keeps warnings/errors).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
