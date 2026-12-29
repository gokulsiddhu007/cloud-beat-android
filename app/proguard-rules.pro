# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.cloudbeat.app.data.**$$serializer { *; }
-keepclassmembers class com.cloudbeat.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.cloudbeat.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
