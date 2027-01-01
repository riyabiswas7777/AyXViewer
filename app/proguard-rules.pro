# Keep Room entities, DAOs, database constructors, and Kotlin metadata
-keep class ayx.viewer.data.models.** { *; }
-keep class ayx.viewer.data.database.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class kotlin.Metadata { *; }

# Keep Media3 / ExoPlayer runtime reflection hooks
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.datasource.** { *; }

# Keep org.json / coroutines safe under R8
-dontwarn org.codehaus.mojo.animal_sniffer.**
