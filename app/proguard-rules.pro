# DayKeeper ProGuard Rules

# Keep Hilt generated code
-keep class dagger.hilt.** { *; }
-keep class com.daykeeper.**Hilt* { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }

# Keep Room entities, DAOs, and database
-keep class com.daykeeper.data.local.entity.** { *; }
-keep class com.daykeeper.data.local.dao.** { *; }
-keep class com.daykeeper.data.local.converter.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep Kotlin serialization
-keep class kotlinx.serialization.** { *; }
-keep class com.daykeeper.domain.model.** { *; }

# Keep Compose
-keep class androidx.compose.** { *; }
-keep class com.daykeeper.ui.** { *; }

# Keep DataStore
-keep class androidx.datastore.** { *; }

# Keep WorkManager
-keep class androidx.work.** { *; }

# Keep Navigation
-keep class androidx.navigation.** { *; }

# Keep Coroutines
-keep class kotlinx.coroutines.** { *; }

# Keep DateTime
-keep class kotlinx.datetime.** { *; }

# Keep Okio
-keep class okio.** { *; }

# Keep Hilt ViewModel
-keep class dagger.hilt.android.lifecycle.** { *; }

# Keep Accompanist
-keep class com.google.accompanist.** { *; }

# Keep AlarmManager/NotificationManager related
-keep class android.app.AlarmManager { *; }
-keep class android.app.NotificationManager { *; }
-keep class android.app.PendingIntent { *; }
-keep class android.content.BroadcastReceiver { *; }

# Keep our reminder receivers
-keep class com.daykeeper.reminder.receiver.** { *; }

# Keep Voice/ SpeechRecognizer
-keep class android.speech.SpeechRecognizer { *; }
-keep class android.speech.RecognitionListener { *; }

# Prevent obfuscation of resource IDs
-keep class com.daykeeper.R
-keep class com.daykeeper.R$* { *; }

# Keep Parcelable/Serializable
-keepclassmembers class * implements android.os.Parcelable {
    static ** CREATOR;
}

# Keep enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Allow optimization but keep line numbers for debugging
-keepattributes SourceFile,LineNumberTable

# Remove logging in release (optional)
# -assumenosideeffects class android.util.Log {
#     public static *** d(...);
#     public static *** v(...);
#     public static *** i(...);
#     public static *** w(...);
# }