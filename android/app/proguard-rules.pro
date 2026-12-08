# My World Release R8 / ProGuard Keep Rules

# WebRTC native JNI bindings
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.myworld.**$$serializer { *; }
-keepclassmembers class com.myworld.** {
    *** Companion;
}
-keepclasseswithmembers class com.myworld.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.myworld.** { *; }
-dontwarn androidx.room.paging.**

# Hilt & WorkManager Worker constructors
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Google Credential Manager / Play Services Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**

# Strip verbose debug logs in release APK/AAB
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
