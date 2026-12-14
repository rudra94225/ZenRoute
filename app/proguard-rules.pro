# Preserve Kotlin metadata, generics, annotations & coroutine internals safely
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# Keep application & manifest entrypoints explicitly (AGP also keeps manifest components)
-keep class com.zenroute.router.ZenRouteApp { *; }
-keep class com.zenroute.router.MainActivity { *; }
-keep class com.zenroute.router.ProcessTextActivity { *; }
-keep class com.zenroute.router.service.** { *; }

# Keep Kotlin coroutines & Flow machinery intact under R8
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# ZXing QR encoder (uses only QRCodeWriter)
-dontwarn com.google.zxing.**
