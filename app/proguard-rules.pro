# App-specific R8 keep rules. Library needs (Ktor, kotlinx.serialization,
# Compose, Maps) are covered by their bundled consumer rules — add rules here
# only when a release build demonstrably breaks without them.

# WorkManager instantiates its Room database reflectively; R8 full mode strips
# the generated no-arg constructor without this (startup crash:
# NoSuchMethodException androidx.work.impl.WorkDatabase_Impl.<init>).
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Play In-App Review (review-ktx 2.0.2, FR18a) carries an annotation from
# Google Play services that its dependencies do not ship. Nothing needs it at
# runtime, but R8 stops the release build at the missing class.
-dontwarn com.google.android.gms.common.annotation.NoNullnessRewrite
