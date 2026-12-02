# Keep Glance Widget & Service entry points intact under R8
-keep class com.lockstudio.quicktools.widget.** { *; }
-keep class com.lockstudio.quicktools.service.** { *; }
-keepclassmembers class * extends android.appwidget.AppWidgetProvider {
    <init>();
}
