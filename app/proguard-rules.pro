# kotlinx.serialization : conserver les sérialiseurs générés des modèles.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.printcost3d.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.printcost3d.**$$serializer { *; }
-keepclassmembers class com.printcost3d.** {
    *** Companion;
}
-keepclasseswithmembers class com.printcost3d.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# Parseurs XML système
-dontwarn org.w3c.dom.**
-dontwarn org.xml.sax.**
