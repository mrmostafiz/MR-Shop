# Keep @Keep annotated Firebase models and data transfer objects
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

-keep @androidx.annotation.Keep class * {
    *;
}
-keepclassmembers @androidx.annotation.Keep class * {
    *;
}

-keep class com.example.sync.firebase.** { *; }
-keep class com.example.data.entities.** { *; }

# Moshi & Retrofit
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# AndroidX Biometric & Credential Manager
-keep class androidx.biometric.** { *; }
-keep class androidx.credentials.** { *; }

# Keep source file and line numbers for crash diagnostics while shrinking
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
