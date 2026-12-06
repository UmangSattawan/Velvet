# Velvet R8 Full Mode Rules — Maximum performance & smallest APK size

# Aggressive bytecode optimization
-optimizationpasses 5
-allowaccessmodification

# Strip debug/verbose/info logging in Release builds for zero log overhead
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}

# Preserve WebView @JavascriptInterface bridge methods used by BotGuard attestation
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*,JavascriptInterface

# Preserve kotlinx.serialization models & generated serializers (navigation routes, auth vault)
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ignitrondev.umangsattawan.**$$serializer { *; }
-keepclassmembers class com.ignitrondev.umangsattawan.** {
    *** Companion;
}
-keepclasseswithmembers class com.ignitrondev.umangsattawan.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve InnerTubeX & Ktor serialization models
-keep,includedescriptorclasses class com.metrolist.innertubex.**$$serializer { *; }
-keepclasseswithmembers class com.metrolist.innertubex.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Silence harmless optional platform warnings from OkHttp / Ktor / Coroutines
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.StringConcatFactory
-dontwarn javax.annotation.**
-dontwarn sun.misc.Unsafe
