# Keep Kotlinx Serialization DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.clotheme.core.network.**$$serializer { *; }
-keepclassmembers class com.clotheme.core.network.** {
    *** Companion;
}
-keepclasseswithmembers class com.clotheme.core.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.clotheme.core.model.** { *; }

# Keep Retrofit & OkHttp
-keepattributes Signature, Exceptions
-keep interface com.clotheme.core.network.ClotheMeApi { *; }

# Keep MediaPipe
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.lang.model.**
