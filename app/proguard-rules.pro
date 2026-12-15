# =========================================================
# Hardened R8 / ProGuard Rules for AuraPod Pro (Release)
# =========================================================

# Aggressive obfuscation & repackaging to resist reverse engineering
-repackageclasses 'o'
-allowaccessmodification

# Strip verbose debug/info logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep Android entry points, services, receivers & FileProvider
-keep public class com.aurades.app.MainActivity { *; }
-keep public class com.aurades.app.service.SleepTimerService { *; }
-keep public class com.aurades.app.service.FocusSoundService { *; }
-keep public class com.aurades.app.service.AuraAudioService { *; }
-keep public class com.aurades.app.service.AuraNotificationRestoreReceiver { *; }
-keep public class com.aurades.app.service.BootReceiver { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class androidx.core.content.FileProvider { *; }

# Keep BuildConfig version metadata used by the OTA update checker
-keep class com.aurades.app.BuildConfig {
    public static final int VERSION_CODE;
    public static final java.lang.String VERSION_NAME;
    public static final java.lang.String APPLICATION_ID;
}

# Keep Kotlin metadata minimally needed for Compose/ViewModel reflection
-keep class kotlin.Metadata { *; }
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# OkHttp3 optional TLS provider warnings (Conscrypt / BouncyCastle / OpenJSSE)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# Mozilla GeckoView JNI, WebExtension, and native rendering preservation rules
-keep class org.mozilla.geckoview.** { *; }
-keep class org.mozilla.gecko.** { *; }
-keepclassmembers class org.mozilla.gecko.** {
    native <methods>;
    *;
}
-keepclassmembers class org.mozilla.geckoview.** {
    native <methods>;
    *;
}
-keep class * implements org.mozilla.gecko.util.SerializableParcelable { *; }
-keep @org.mozilla.gecko.annotation.* class * { *; }
-keepclassmembers class * {
    @org.mozilla.gecko.annotation.* *;
}
-dontwarn org.mozilla.geckoview.**
-dontwarn org.mozilla.gecko.**
-dontwarn org.yaml.snakeyaml.**
