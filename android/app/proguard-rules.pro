# JNA (used by the UniFFI-generated bindings) relies on reflection / native
# method names; keep it intact. R8 is enabled for release builds.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keepclassmembers class * implements com.sun.jna.** { *; }
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn javax.imageio.**
-dontwarn com.sun.jna.platform.**

# UniFFI-generated bindings (uniffi.ipn_mobile.*) and callback interfaces are
# looked up via JNA/JNI by exact class and method name.
-keep class uniffi.** { *; }
-keepclassmembers class uniffi.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Rust calls this JNI entry point (Java_io_github_steeb_1k_nullgate_RustlsSetup_...)
# by its exact mangled name.
-keep class io.github.steeb_k.nullgate.RustlsSetup { *; }

# rustls-platform-verifier's Kotlin support classes are called from Rust via JNI.
-keep class org.rustls.** { *; }
-keep class rustls.** { *; }

# ZXing/JourneyApps use reflection and manifest-instantiated activities.
-keep class com.google.zxing.** { *; }
-keep class com.journeyapps.barcodescanner.** { *; }
-dontwarn com.google.zxing.client.j2se.**
