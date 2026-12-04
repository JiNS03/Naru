# kotlinx.serialization: @Serializable 클래스 유지
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.daejeontransit.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.daejeontransit.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
