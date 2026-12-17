-keep class app.cinekano.PhoneMetadata$CachedEntry { *; }
-keep class app.cinekano.core.MetadataClient$* { *; }

# ML Kit obtains its translator factory via the component registrar at runtime.
-keep class com.google.mlkit.common.sdkinternal.** { *; }
-keep class com.google.mlkit.nl.translate.internal.** { *; }
-keep class com.google.mlkit.nl.languageid.internal.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
