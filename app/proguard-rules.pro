# DeepSeek · R8 规则（M640）
# 说明：本项目没有手写反射，唯一的隐式反射来自 kotlinx.serialization 的编译器插件生成代码。

-keepattributes *Annotation*, InnerClasses, Signature
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# --- kotlinx.serialization ---
-keep,includedescriptorclasses class com.deepseek.android.**$$serializer { *; }
-keepclassmembers class com.deepseek.android.** {
    *** Companion;
}
-keepclasseswithmembers class com.deepseek.android.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.deepseek.android.**$Companion { *; }

# 序列化用到的枚举常量名不能被混淆（JSON 里存的是名字）
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- OkHttp / Okio ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- AndroidX / Compose 常规 ---
-keep class androidx.lifecycle.** { *; }
-dontwarn androidx.**

# 保留行号，线上崩溃栈才有意义
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
