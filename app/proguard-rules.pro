# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class com.example.llmchat.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.example.llmchat.**$$serializer { *; }
