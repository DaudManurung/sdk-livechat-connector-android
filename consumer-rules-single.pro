# Consumer rules khusus AAR tunggal (fat AAR).
# Library pihak ketiga digabung dan package-nya digeser, jadi aturan bawaan library
# (META-INF/proguard/*) tidak berlaku lagi dan harus ditulis ulang dengan nama baru.
# Prefix hasil relocation: com.imi.dolphin.livechat.shaded

# ---- EventBus (bagian API publik SDK, package: com.imi.dolphin.livechat.eventbus) ----
# App client memakai @Subscribe lewat refleksi. Tanpa aturan ini R8 membuang handler-nya.
-keepclassmembers class * {
    @com.imi.dolphin.livechat.eventbus.Subscribe <methods>;
}
-keep enum com.imi.dolphin.livechat.eventbus.ThreadMode { *; }
-keepclassmembers class * extends com.imi.dolphin.livechat.eventbus.util.ThrowableFailureEvent {
    <init>(java.lang.Throwable);
}

# ---- Retrofit ----
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault
-dontwarn com.imi.dolphin.livechat.shaded.retrofit2.KotlinExtensions
-dontwarn com.imi.dolphin.livechat.shaded.retrofit2.KotlinExtensions$*
-if interface * { @com.imi.dolphin.livechat.shaded.retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keep,allowobfuscation,allowshrinking interface com.imi.dolphin.livechat.shaded.retrofit2.Call
-keep,allowobfuscation,allowshrinking class com.imi.dolphin.livechat.shaded.retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# ---- Gson ----
-keep class com.imi.dolphin.livechat.shaded.gson.reflect.TypeToken { *; }
-keep class * extends com.imi.dolphin.livechat.shaded.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.imi.dolphin.livechat.shaded.gson.annotations.SerializedName <fields>;
}
-keep class * implements com.imi.dolphin.livechat.shaded.gson.TypeAdapterFactory
-keep class * implements com.imi.dolphin.livechat.shaded.gson.JsonSerializer
-keep class * implements com.imi.dolphin.livechat.shaded.gson.JsonDeserializer
-dontwarn sun.misc.**

# ---- OkHttp / Okio ----
-dontwarn com.imi.dolphin.livechat.shaded.okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.codehaus.mojo.animal_sniffer.*

# ---- RxJava ----
-dontwarn java.util.concurrent.Flow*
