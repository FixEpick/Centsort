# PDFBox-Android — ресурсы шрифтов/glyphlist должны сохраниться при R8
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**

# SQLCipher — нативные методы не должны обфусцироваться
-keep class net.zetetic.database.sqlcipher.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Room — сгенерированные имплементации
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * { @androidx.room.* <methods>; }
-dontwarn androidx.room.paging.**

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper
-keepclasseswithmembers class * { @dagger.hilt.android.qualifiers.* <methods>; }
-keep class * extends androidx.hilt.work.HiltWorker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }

# Kotlinx / DataStore / Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepclassmembers class * { @kotlinx.serialization.* <methods>; }

# ZXing
-keep class com.google.zxing.** { *; }
-keepclassmembers enum * { *; }
