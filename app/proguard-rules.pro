# ReedFlow R8 / ProGuard rules for Google Play release builds
# Keep Compose & Kotlin metadata intact where reflection is used by future serialization/Room layers.
-keepattributes *Annotation*,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
