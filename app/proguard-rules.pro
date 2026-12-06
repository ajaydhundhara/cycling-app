# VELO release rules. Libraries in use (Compose, Hilt, Navigation, DataStore,
# kotlinx.serialization) ship their own consumer rules.

# Type-safe navigation routes are serialized by class; keep their serializers.
-keepclassmembers @kotlinx.serialization.Serializable class com.velo.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
