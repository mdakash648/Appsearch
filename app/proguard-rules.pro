# AppKhoji ProGuard / R8 rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Keep kotlinx.serialization serializers generated in this app
-if @kotlinx.serialization.Serializable class com.akash.appkhoji.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class com.akash.appkhoji.**
-keepclasseswithmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.akash.appkhoji.**$$serializer {
    *;
}
