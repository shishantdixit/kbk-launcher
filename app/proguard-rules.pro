# kotlinx.serialization: keep generated serializers for the export file.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.kbk.launcher.** {
    *** Companion;
}
-keepclasseswithmembers class com.kbk.launcher.** {
    kotlinx.serialization.KSerializer serializer(...);
}
