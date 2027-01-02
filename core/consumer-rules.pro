# Consumer ProGuard / R8 Rules for :core (shared across :app and future :tv)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# WebView JS <-> Kotlin bridge
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.lampa.nativeapp.plugin.PluginBridge$NativeJsBridge { *; }
-keepclassmembers class com.lampa.nativeapp.plugin.** { *; }

# Jellyfin Media3 FFmpeg audio decoder loaded via reflection
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-dontwarn androidx.media3.decoder.ffmpeg.**

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lampa.nativeapp.data.model.**$$serializer { *; }
-keepclassmembers class com.lampa.nativeapp.data.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.lampa.nativeapp.data.local.**$$serializer { *; }
-keepclassmembers class com.lampa.nativeapp.data.local.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.lampa.nativeapp.data.remote.**$$serializer { *; }
-keepclassmembers class com.lampa.nativeapp.data.remote.** {
    *** Companion;
}

# Room Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
