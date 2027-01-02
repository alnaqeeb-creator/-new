# Keep Room entities & WorkManager workers
-keep class com.smartdaftar.ai.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.work.ListenableWorker
-keepattributes *Annotation*
