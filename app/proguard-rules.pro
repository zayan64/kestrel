# Keep GeckoView & Mozilla JNI reflection surfaces intact under R8
-keep class org.mozilla.gecko.** { *; }
-keep class org.mozilla.geckoview.** { *; }
-keep interface org.mozilla.gecko.** { *; }
-keep interface org.mozilla.geckoview.** { *; }
-keepclassmembers class * {
    @org.mozilla.gecko.annotation.** *;
}
-dontwarn org.mozilla.gecko.**
-dontwarn org.mozilla.geckoview.**
-dontwarn org.mozilla.thirdparty.**
