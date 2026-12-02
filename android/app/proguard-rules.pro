-keep class com.example.android.mmslib.** { *; }
-keep class app.sable.telephony.** { *; }
-keep class app.sable.widget.** { *; }
-keep class app.sable.db.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
-dontwarn okhttp3.**
-dontwarn javax.annotation.**
