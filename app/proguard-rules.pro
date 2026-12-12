# Keep all JARVIS application classes, models, services, and UI intact
-keep class com.example.** { *; }
-keepclassmembers class com.example.** { *; }

# Keep AndroidManifest components and reflection targets
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.accessibilityservice.AccessibilityService
-keep public class * extends android.service.notification.NotificationListenerService

# Keep Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Keep Kotlin Metadata & Coroutines & Serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-keepclassmembers class **$Companion { *** serializer(...); }

# Keep Firebase AI Logic, App Check, Recaptcha & Play Services
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.android.recaptcha.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn okhttp3.**
-dontwarn io.ktor.**

# Keep line numbers for clean stack traces
-keepattributes SourceFile,LineNumberTable
