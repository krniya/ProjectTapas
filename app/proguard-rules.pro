# Tapas release rules. Room, DataStore, Navigation 3 and kotlinx.serialization ship their
# own consumer rules; these cover what's specific to this app.

# Backup file models are (de)serialised by generated serializers; keep their names stable so
# the JSON field names never change between builds.
-keep,includedescriptorclasses class app.tapas.data.backup.** { *; }
-keepclassmembers class app.tapas.data.backup.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Navigation keys are saved in the back stack by their serializers.
-keep class app.tapas.*Key { *; }
-keep class app.tapas.*Key$Companion { *; }

# Glance creates ActionCallback classes reflectively with their no-argument constructor.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { public <init>(); }

# Glance runs widget sessions through WorkManager, which creates its input mergers and workers
# reflectively. Without these, R8 strips the constructors and every widget session fails
# ("OverwritingInputMerger has no zero argument constructor"), leaving widgets stuck loading.
-keep class * extends androidx.work.InputMerger { public <init>(); }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
