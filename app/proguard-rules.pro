# OkHttp optional TLS providers not bundled in the app.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# JNI entry points of the bundled tinyasr library are looked up by exact JNI symbol names.
-keep class pro.opencode.mobile.data.TinyAsrNative {
    native <methods>;
}

# Keep line numbers for readable crash reports without disabling optimization.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
