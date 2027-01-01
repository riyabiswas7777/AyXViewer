# Preserve Room entities, DAOs, and Media3/Compose reflection metadata
-keep class ayx.viewer.data.models.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.media3.**
