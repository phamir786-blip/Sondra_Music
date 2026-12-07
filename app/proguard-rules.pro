# Sondra R8 Optimization & Shrinking Rules (Amir.Inc)
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'o'

# Keep Media3 / ExoPlayer & Nextlib FFmpeg JNI Decoder classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class io.github.anilbeesetti.nextlib.** { *; }
-dontwarn io.github.anilbeesetti.nextlib.**

# Keep Android AudioEffect & DynamicsProcessing reflection/native hooks
-keep class android.media.audiofx.** { *; }

# Keep DataStore & Coroutines
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Preserve Compose & Service entrypoints
-keep class com.example.audio.SondraPlaybackService { *; }
-keep class com.example.MainActivity { *; }
