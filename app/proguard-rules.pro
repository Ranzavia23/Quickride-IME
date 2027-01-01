# Keep kotlinx.serialization serializers and local data models under R8 minification
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.quickride.ime.data.**$$serializer { *; }
-keep class com.quickride.ime.data.QuickTemplate { *; }
-keep class com.quickride.ime.data.ImePreferences { *; }
-keep enum com.quickride.ime.data.KeyboardThemeMode { *; }
-keepclassmembers class com.quickride.ime.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.quickride.ime.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
