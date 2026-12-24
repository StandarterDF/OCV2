# OkHttp optional TLS providers not bundled in the app.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep line numbers for readable crash reports without disabling optimization.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
