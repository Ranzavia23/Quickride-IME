# Keep kotlinx.serialization serializers for QuickTemplate and KeyboardThemeMode
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.quickride.ime.data.**$$serializer { *; }
-keepclassmembers class com.quickride.ime.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.quickride.ime.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
