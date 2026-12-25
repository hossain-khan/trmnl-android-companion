# Preserve clean line numbers for release crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Ensure WorkManager's reflection-based worker lookup preserves CompanionSyncWorker FQCN
-keep class us.trmnl.companion.core.sync.CompanionSyncWorker { *; }

# Preserve no-arg constructors for ML Kit Firebase ComponentRegistrars instantiated via reflection
# by ComponentDiscovery during MlKitInitProvider.onCreate() (stripped under R8 full mode).
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
