# Ukraine Radio — release R8 rules.
# Minification is currently OFF for the milestone build (see
# app/build.gradle.kts); these keeps are in place so the day it is
# enabled the reflective constructors below survive shrinking:
# - Room / WorkDatabase (fleet lesson, Screw Sort 2026-11-29)
# - Firebase component registrars incl. CrashlyticsRegistrar — without
#   this keep R8 shrinks the nullary constructor and Crashlytics is
#   DARK at runtime despite config proof (fleet lesson, 2026-11-30).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
-keep class com.google.firebase.**.*Registrar { <init>(); }
