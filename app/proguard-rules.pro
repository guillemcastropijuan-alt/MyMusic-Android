# Datos que se guardan en JSON (kotlinx.serialization)
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers @kotlinx.serialization.Serializable class com.guillem.mymusic.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.guillem.mymusic.**$$serializer { *; }
-keepclassmembers enum com.guillem.mymusic.** { *; }

# Servicio, widget y actividad (se abren por su nombre)
-keep class com.guillem.mymusic.player.PlaybackService
-keep class com.guillem.mymusic.widget.NowPlayingWidget

-dontwarn com.google.errorprone.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-dontwarn kotlinx.serialization.**
