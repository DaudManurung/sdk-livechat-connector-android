# Consumer rules: otomatis dipakai app yang memakai AAR ini.

# Atribut yang dibutuhkan reflection (Gson/Jackson/Retrofit/annotation)
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Public API SDK
-keep class com.imi.dolphin.livechat.DolphinLiveChat { *; }
-keep class com.imi.dolphin.livechat.DolphinLiveChatFactory { *; }
-keep class com.imi.dolphin.livechat.DolphinLiveChatConnector { *; }
-keep interface com.imi.dolphin.livechat.contract.** { *; }

# Model & event: di-parse Gson/Jackson, di-post lewat EventBus, dan dibaca oleh app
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

# Kotlin data class (copy/componentN) + Jackson Kotlin module
-keep class kotlin.Metadata { *; }
-keepclassmembers class com.imi.dolphin.livechat.** {
    <init>(...);
}

# Retrofit: method yang di-generic-kan harus tetap utuh
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
