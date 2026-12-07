# kotlinx.serialization: @Serializable 클래스 유지
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.daejeontransit.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.daejeontransit.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 카카오맵 SDK (JNI로 부르는 클래스가 있어 축소·난독화에서 제외)
-keep class com.kakao.vectormap.** { *; }
-keep interface com.kakao.vectormap.** { *; }
