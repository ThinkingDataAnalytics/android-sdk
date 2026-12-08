# The Gradle plugin inserts direct bytecode calls before the app runs R8.
# Only names reached dynamically at runtime need consumer rules.

# TRouter discovers the generated table and constructs its targets by name.
-if class cn.thinkingdata.core.router.TRouter
-keep,allowoptimization class cn.thinkingdata.module.routes.AnalyticModuleRouter {
    public static java.util.Map getRouterMap();
}
-if class cn.thinkingdata.core.router.TRouter
-keep,allowoptimization class cn.thinkingdata.analytics.ThinkingAnalyticsPlugin,cn.thinkingdata.analytics.ThinkingAnalyticsProvider {
    public <init>();
}

# WebView invokes this method through the JavaScript bridge.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers,allowoptimization class cn.thinkingdata.analytics.TDWebAppInterface {
    @android.webkit.JavascriptInterface public <methods>;
}

# Screen tracking reads annotations on Activity and Fragment classes at runtime.
-keep,allowshrinking,allowoptimization,allowobfuscation @interface cn.thinkingdata.analytics.ThinkingDataAutoTrackAppViewScreenUrl,cn.thinkingdata.analytics.ThinkingDataFragmentTitle,cn.thinkingdata.analytics.ThinkingDataIgnoreTrackAppClick,cn.thinkingdata.analytics.ThinkingDataIgnoreTrackAppViewScreen,cn.thinkingdata.analytics.ThinkingDataIgnoreTrackAppViewScreenAndAppClick {
    public <methods>;
}
-keep,allowshrinking,allowoptimization,allowobfuscation @cn.thinkingdata.analytics.ThinkingDataAutoTrackAppViewScreenUrl class *
-keep,allowshrinking,allowoptimization,allowobfuscation @cn.thinkingdata.analytics.ThinkingDataFragmentTitle class *
-keep,allowshrinking,allowoptimization,allowobfuscation @cn.thinkingdata.analytics.ThinkingDataIgnoreTrackAppClick class *
-keep,allowshrinking,allowoptimization,allowobfuscation @cn.thinkingdata.analytics.ThinkingDataIgnoreTrackAppViewScreen class *
-keep,allowshrinking,allowoptimization,allowobfuscation @cn.thinkingdata.analytics.ThinkingDataIgnoreTrackAppViewScreenAndAppClick class *

# Optional permission helper is looked up by name.
-if class cn.thinkingdata.analytics.ThinkingAnalyticsSDK
-keep,allowoptimization class android.support.v4.content.ContextCompat,androidx.core.content.ContextCompat {
    public static int checkSelfPermission(android.content.Context, java.lang.String);
}
