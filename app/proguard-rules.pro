# R8 rules for Coffee Music Player. Most libraries (Media3, Room, OkHttp,
# kotlinx.serialization, Coil, Koin) ship their own consumer rules.

# Keep line numbers for readable crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# jaudiotagger looks up some classes reflectively and references desktop Java APIs
# (AWT / ImageIO / Swing) that don't exist on Android.
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**

# WorkManager (Glance widget sessions) creates input mergers reflectively; keep their constructors
# even if a dependency drags in an old work-runtime whose rules keep only the classes.
-keepclassmembers class * extends androidx.work.InputMerger { public <init>(); }
