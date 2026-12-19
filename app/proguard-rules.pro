-keep class rikka.shizuku.** { *; }
-keep class dev.obsidian.frameforge.nativebridge.NativeProbe { *; }
-keep class dev.obsidian.frameforge.privileged.** { *; }
-keep class org.conscrypt.** { *; }
-keep class com.android.org.conscrypt.** { *; }
-dontwarn org.conscrypt.**
-dontwarn com.android.org.conscrypt.**
-dontwarn javax.naming.**
-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl
-keep class dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService** { *; }
-keep class dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService$Stub { *; }
-keep class dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService$Stub$Proxy { *; }
-keep class dev.obsidian.frameforge.shizuku.FrameForgeUserService { *; }
-keepclassmembers class dev.obsidian.frameforge.shizuku.FrameForgeUserService {
    <init>(...);
}
-keepclasseswithmembernames class * {
    native <methods>;
}
