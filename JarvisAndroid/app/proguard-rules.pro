# MediaPipe GenAI (LiteRT-LM) — classes are entered via JNI/reflection; keep surface intact.
-dontwarn com.google.mediapipe.**
-keep class com.google.mediapipe.** { *; }

# Native methods loaded from bundled JNI libraries
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep Kotlin metadata for kotlinx reflection in release shrunk builds
-keep class kotlin.Metadata { *; }
