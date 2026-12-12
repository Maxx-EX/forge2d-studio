
# 我们的包不参与重命名（JNI 符号名与类名强绑定）
-keep class com.forge2d.studio.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
