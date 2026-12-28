# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.familytracker.**$$serializer { *; }
-keepclassmembers class com.example.familytracker.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.familytracker.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Supabase / Ktor / OkHttp
-dontwarn io.ktor.**
-dontwarn io.github.jan.supabase.**
-dontwarn org.slf4j.**

# MapLibre Native Android
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**

# ZXing & ML Kit
-dontwarn com.google.zxing.**
-dontwarn com.google.mlkit.**
