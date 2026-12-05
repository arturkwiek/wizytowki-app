# Added to the app's R8 rules only for test runs against the release build
# (-Pwizytowki.testBuildType=release, #145). Tests call app and library code (test runner,
# Compose test, coroutines, Kotlin, constructors with defaults) that the app itself never uses,
# so R8 would remove or reshape it. Kept here, while third-party libraries the app depends on
# (ML Kit, Play services, SQLCipher) are still shrunk as in the real release: the tests catch
# missing keep rules where a broken release would actually fail.
-dontobfuscate
-keep class com.wizytowki.** { *; }
-keep class androidx.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
