# Keep Google Filament JNI callbacks and reflection hooks intact in release builds
-keep class com.google.android.filament.** { *; }
-keep class com.google.android.filament.gltfio.** { *; }
-keep class com.google.android.filament.utils.** { *; }
-dontwarn com.google.android.filament.**
