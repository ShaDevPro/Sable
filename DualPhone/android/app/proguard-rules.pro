# R8 (minify + shrinkResources) est actif sur la release. Ces règles verrouillent
# les points d'entrée Telecom / Hilt / Room afin qu'ils ne soient jamais supprimés
# ni renommés par l'optimiseur.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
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
-dontwarn javax.annotation.**
