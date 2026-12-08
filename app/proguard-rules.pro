# ReedFlow R8 / ProGuard rules for Google Play release builds
-keepattributes *Annotation*,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# WorkManager 2.10 bundles Room 2.6.1, whose consumer rule keeps RoomDatabase
# subclasses but not their no-arg constructors. R8 full mode (AGP 8+ default)
# then strips WorkDatabase_Impl.<init>(), and the release build crashes at
# startup inside androidx.startup.InitializationProvider. Keep it explicitly.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# OkHttp / platform TLS warnings
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
