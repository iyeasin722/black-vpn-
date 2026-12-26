# Black VPN release ProGuard / R8 rules

# ---------------------------------------------------------------------------
# OpenVPN 3 Core native engine & JNI bridges
# ---------------------------------------------------------------------------

# Preserve all JNI native method signatures and descriptors.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Looked up directly by FindClass("com/tahmidx/vpn/vpn/OpenVpn3Native")
# and bound via RegisterNatives in tahmidx_vpn_engine_jni.cpp.
-keep class com.tahmidx.vpn.vpn.OpenVpn3Native {
    native <methods>;
}

# Callback methods resolved dynamically via GetMethodID on the bridge object
# passed to OpenVpn3Native.nativeCreate(bridge, profile, debugLog).
-keep class com.tahmidx.vpn.vpn.OpenVpn3TunnelBridge {
    boolean tunBuilderNew();
    boolean tunBuilderSetLayer(int);
    boolean tunBuilderSetRemoteAddress(java.lang.String, boolean);
    boolean tunBuilderAddAddress(java.lang.String, int, java.lang.String, boolean, boolean);
    boolean tunBuilderSetRouteMetricDefault(int);
    boolean tunBuilderAddRoute(java.lang.String, int, int, boolean);
    boolean tunBuilderExcludeRoute(java.lang.String, int, int, boolean);
    boolean tunBuilderRerouteGateway(boolean, boolean, int);
    boolean tunBuilderSetDnsOptions(java.lang.String[], java.lang.String[]);
    boolean tunBuilderSetMtu(int);
    boolean tunBuilderSetSessionName(java.lang.String);
    boolean tunBuilderSetAllowFamily(int, boolean);
    boolean tunBuilderSetAllowLocalDns(boolean);
    int tunBuilderEstablish();
    boolean tunBuilderPersist();
    java.lang.String[] tunBuilderGetLocalNetworks(boolean);
    void tunBuilderEstablishLite();
    void tunBuilderTeardown(boolean);
    boolean protectSocket(int);
    void onNativeEvent(java.lang.String, java.lang.String, boolean, boolean);
    void onNativeLog(java.lang.String);
}

# Preserve name-mangled JNI diagnostic and smoke-test entry points.
-keep class com.tahmidx.vpn.nativebridge.** {
    native <methods>;
}

# ---------------------------------------------------------------------------
# kotlinx.serialization (SpeedTestModels, UsageAccounting, and future models)
# ---------------------------------------------------------------------------

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Keep `Companion` objects and `serializer()` factory methods on @Serializable classes.
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tahmidx.vpn.**$$serializer { *; }
-keepclassmembers class com.tahmidx.vpn.** {
    *** Companion;
}
-keepclasseswithmembers class com.tahmidx.vpn.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    <init>(int, ...);
}
-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep @Serializable enum constants intact for string-based JSON serialization.
-keepclassmembers enum com.tahmidx.vpn.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Explicitly preserve current @Serializable data models and enums.
-keep class com.tahmidx.vpn.data.speedtest.NetworkPath { *; }
-keep class com.tahmidx.vpn.data.speedtest.SpeedTestResult { *; }
-keep class com.tahmidx.vpn.data.usage.UsageTotals { *; }
-keep class com.tahmidx.vpn.data.usage.UsageLedger { *; }

# Keep stack trace line numbers legible for crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
