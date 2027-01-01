# Prism ProGuard / R8 Rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep WebView JS <-> Kotlin bridge class and methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.lampa.nativeapp.plugin.PluginBridge$NativeJsBridge { *; }
-keepclassmembers class com.lampa.nativeapp.plugin.** { *; }

# Keep Jellyfin Media3 FFmpeg audio decoder loaded via reflection by DefaultRenderersFactory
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

# Home screen Glance / AppWidgetProvider & WorkManager Workers
-keep class com.lampa.nativeapp.widget.** { *; }
-keep class com.lampa.nativeapp.worker.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# OkHttp / Coil
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
