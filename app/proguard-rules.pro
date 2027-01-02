# Mishkat ProGuard / R8 Rules
# Preserve generic signatures and annotations for Gson and Retrofit
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# Keep Gson TypeToken subclasses and @SerializedName fields
-keep class com.google.gson.reflect.TypeToken
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep Mishkat data models serialized/deserialized via Gson or stored in SQLite/JSON backups
-keep class com.example.mishkat.data.model.** { *; }
-keep class com.example.mishkat.data.local.** { *; }
-keep class com.example.mishkat.data.backup.** { *; }
-keep class com.example.mishkat.data.audit.** { *; }
-keep class com.example.mishkat.data.vocabulary.** { *; }

# Remote fallback models
-keep class com.example.mishkat.data.remote.** { *; }

# Keep WorkManager Workers, WorkDatabase_Impl, Room databases, and Widget Receiver instantiated via reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-dontwarn androidx.sqlite.db.**
-dontwarn androidx.work.impl.**
-keep class com.example.mishkat.widget.DailyHadithWidgetProvider { *; }

