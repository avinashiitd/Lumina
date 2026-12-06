# Keep Lumina data classes & JSON structures safe under R8
-keep class app.lumina.tv.data.** { *; }

# Keep Media3 / ExoPlayer reflectively accessed classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp / Kotlin coroutines / Coil
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn coil.**

# Keep embedded YouTube player JS bridge & JavascriptInterface callbacks safe under R8
-keepattributes *Annotation*,JavascriptInterface
-keep class com.pierfrancescosoffritti.androidyoutubeplayer.** { *; }
-keepclassmembers class com.pierfrancescosoffritti.androidyoutubeplayer.** {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn com.pierfrancescosoffritti.androidyoutubeplayer.**
