# ClinNote ProGuard / R8 Rules

# Keep Moshi generated JsonAdapters and domain models
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keep class com.example.domain.model.** { *; }
-keep class com.example.data.local.** { *; }
