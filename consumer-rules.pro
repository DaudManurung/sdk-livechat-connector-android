# Consumer rules: otomatis dipakai app yang memakai AAR ini.

# Atribut yang dibutuhkan reflection (Gson/Retrofit/annotation)
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Public API SDK
-keep class com.imi.dolphin.livechat.DolphinLiveChat { *; }
-keep class com.imi.dolphin.livechat.DolphinLiveChatFactory { *; }
-keep class com.imi.dolphin.livechat.DolphinLiveChatConnector { *; }
-keep interface com.imi.dolphin.livechat.contract.** { *; }

# Model & event: di-parse Gson, di-post lewat EventBus, dan dibaca oleh app
-keep class com.imi.dolphin.livechat.model.** { *; }
-keep enum com.imi.dolphin.livechat.model.** { *; }

# Retrofit service
-keep interface com.imi.dolphin.livechat.client.** { *; }
-keep interface com.imi.dolphin.livechat.service.** { *; }

# Annotation @Encrypt dibaca lewat reflection
-keep @interface com.imi.dolphin.livechat.model.annotation.Encrypt
-keepclassmembers class * {
    @com.imi.dolphin.livechat.model.annotation.Encrypt <fields>;
}

# Kotlin data class (copy/componentN)
-keep class kotlin.Metadata { *; }
-keepclassmembers class com.imi.dolphin.livechat.** {
    <init>(...);
}

# Retrofit: method yang di-generic-kan harus tetap utuh
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
# R8 full mode membuang generic signature dari tipe return yang tidak di-keep. Tanpa ini Retrofit gagal saat
# membuat service: "Single return type must be parameterized as Single<Foo> or Single<? extends Foo>".
-keep,allowobfuscation,allowshrinking class io.reactivex.rxjava3.core.Single
-keep,allowobfuscation,allowshrinking class io.reactivex.rxjava3.core.Observable
-keep,allowobfuscation,allowshrinking class io.reactivex.rxjava3.core.Flowable
-keep,allowobfuscation,allowshrinking class io.reactivex.rxjava3.core.Maybe
-keep,allowobfuscation,allowshrinking class io.reactivex.rxjava3.core.Completable

-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
