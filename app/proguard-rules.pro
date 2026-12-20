# Keep AccessibilityService and ForegroundService
-keep class com.personal.queuesend.engine.accessibility.QueueSendAccessibilityService { *; }
-keep class com.personal.queuesend.engine.service.AutomationForegroundService { *; }

# Keep kotlinx.serialization navigation routes & serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.personal.queuesend.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.personal.queuesend.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.personal.queuesend.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities & DAOs
-keep class com.personal.queuesend.data.local.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.internal.GeneratedComponent { *; }
