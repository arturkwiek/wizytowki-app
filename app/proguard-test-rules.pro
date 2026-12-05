# Test APK for runs against the R8 build (-Pwizytowki.testBuildType=release, #145).
# Compile-time annotation classes referenced by test libraries are absent on Android.
-dontwarn javax.lang.model.**
-dontwarn com.google.errorprone.annotations.**
