# kotlinx.serialization: Navigationsziele und DTOs behalten
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class ** { *** Companion; }
-keepclasseswithmembers class ** { kotlinx.serialization.KSerializer serializer(...); }
# Ktor/OkHttp
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
