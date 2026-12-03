# ProGuard / R8 configuration for IslandX

-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable

# Keep state models and data classes used across Compose and Services
-keep class com.islandx.app.state.** { *; }
-keep class com.islandx.app.engine.** { *; }

# Keep Service and BroadcastReceiver entry points
-keep class com.islandx.app.service.** extends android.app.Service { *; }
-keep class com.islandx.app.receiver.** extends android.content.BroadcastReceiver { *; }

# Keep Compose Lifecycle owners
-keep class com.islandx.app.service.OverlayLifecycleOwner { *; }

# Suppress harmless warnings
-dontwarn java.lang.invoke.**
