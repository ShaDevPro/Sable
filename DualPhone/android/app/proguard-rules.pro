# R8 is disabled for the delivery APK so Telecom / Hilt entry points cannot be
# stripped on devices we cannot retest here. Rules below are ready if minify is enabled.
-keep class com.dualphone.app.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends android.app.Activity
-keep class * extends android.app.Service
-keep class * extends android.content.BroadcastReceiver
-keep class * extends android.appwidget.AppWidgetProvider
