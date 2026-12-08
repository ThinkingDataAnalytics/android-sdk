# TDPresetModel reads the device identifier through these reflective entry points.
-if class cn.thinkingdata.core.preset.TDPresetModel
-keep,allowoptimization class cn.thinkingdata.core.utils.TASensitiveInfo {
    public <init>();
    public java.lang.String getAndroidID(android.content.Context);
}

-if class cn.thinkingdata.core.preset.TDPresetModel
-keep,allowoptimization class android.support.v4.content.ContextCompat,androidx.core.content.ContextCompat {
    public static int checkSelfPermission(android.content.Context, java.lang.String);
}
