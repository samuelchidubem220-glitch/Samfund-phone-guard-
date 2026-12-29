# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Preserve stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses

# Phone Guard Firestore DTO models & @Keep annotations
-keep @androidx.annotation.Keep class * { *; }
-keep class com.example.data.cloud.** { *; }
-keepclassmembers class com.example.data.cloud.** { *; }

# Firebase Firestore / Auth reflection safety
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Google Credential Manager / Play Services
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# ZXing QR code generation
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

