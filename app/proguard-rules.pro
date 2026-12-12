# --- Kotlinx Serialization (Type-Safe Navigation の ToDoRoute 保護) ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.tsubushiro.todocompose.ui.navigation.** { *; }
-keep,includedescriptorclasses class com.tsubushiro.todocompose.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.tsubushiro.todocompose.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.tsubushiro.todocompose.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Domain Enum (Room Converters / ReminderReceiver で valueOf() を使用) ---
-keepclassmembers enum com.tsubushiro.todocompose.domain.model.Priority { *; }

# --- Room Database ---
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# --- Coroutines ---
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**
