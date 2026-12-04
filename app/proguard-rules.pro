# Keep line numbers and source file attribute obscured while preserving basic crash traceability
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities & DAOs
-keep class com.example.data.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# Keep Sync models and JSON serialization classes
-keep class com.example.update.UpdateInfo { *; }
-keep class com.example.announce.Announcement { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# ZXing QR Code
-keep class com.google.zxing.** { *; }
