# LiteRT uses JNI; keep its classes.
-keep class com.google.ai.edge.litert.** { *; }
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# Google Play model delivery is excluded from the build (see app/build.gradle.kts); LiteRT only
# references it for on-demand model downloads, which Glass Cam does not use.
-dontwarn com.google.android.play.**
-dontwarn com.google.android.gms.**
