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
