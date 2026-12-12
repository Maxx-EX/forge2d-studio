# Forge2D release rules
-keep class com.forge2d.studio.engine.NativeEngine { *; }
-keepclasseswithmembernames class * { native <methods>; }
-keep class org.json.** { *; }
-dontwarn org.json.**
