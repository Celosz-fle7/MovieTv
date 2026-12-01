# Preserve JNI native bridge signatures for Rust libnobuzero_engine.so
-keep class com.nobuzero.stream.nativebridge.NativeHttpClient {
    native <methods>;
}
-keep class com.nobuzero.stream.nativebridge.NativeStreamInspector {
    native <methods>;
}

# Preserve Media3 HLS/DASH factories loaded via reflection by DefaultMediaSourceFactory
-keep class androidx.media3.exoplayer.hls.HlsMediaSource$Factory { <init>(...); }
-keep class androidx.media3.exoplayer.dash.DashMediaSource$Factory { <init>(...); }
-keep class androidx.media3.exoplayer.smoothstreaming.SsMediaSource$Factory { <init>(...); }

# Preserve domain models & data config classes
-keep class com.nobuzero.stream.domain.** { *; }
-keep class com.nobuzero.stream.data.** { *; }
