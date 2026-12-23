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

# Glance 위젯 버튼(↻ 새로고침, 화면 넘기기): 누를 때 클래스 이름으로 찾아 빈 생성자로 만든다.
# 지우면 릴리스 빌드에서 NoSuchMethodException 으로 버튼이 안 먹는다 (1.0.13 에서 발견).
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
