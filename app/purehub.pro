# Enum names are used for widget identifiers, saved state and deep links.
-keepclassmembers enum local.purehub.app.** { *; }
# Android resolves these component names across upgrades, including already pinned widgets.
-keep class local.purehub.app.** extends android.appwidget.AppWidgetProvider { *; }
-keep class local.purehub.app.** extends android.content.BroadcastReceiver { *; }
# Preserve Kotlin serializers for JSON data from older builds and saved editors.
-keep @kotlinx.serialization.Serializable class local.purehub.app.** { *; }
-keep class local.purehub.app.**$$serializer { *; }
