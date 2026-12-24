# Preserve clean line numbers for release crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Ensure WorkManager's reflection-based worker lookup preserves CompanionSyncWorker FQCN
-keep class us.trmnl.companion.core.sync.CompanionSyncWorker { *; }
