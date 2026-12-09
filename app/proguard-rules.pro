# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.esom.styler.**$$serializer { *; }
-keepclassmembers class com.esom.styler.** { *** Companion; }
