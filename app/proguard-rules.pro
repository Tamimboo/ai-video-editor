# Step 16 release keep rules.
# Hand-rolled JSON parsing is used, so no reflection keeps are
# needed for app models. Room and Media3 ship consumer rules;
# these extra keeps guard their generated/entry classes.
-keep class com.aivideoeditor.app.data.** { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
