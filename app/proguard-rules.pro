# Glass Home uses no reflection. Activities, services, receivers and the custom views in layouts are kept by the
# rules the build generates from the manifest and layouts.

# Leanback Android TV Bytecode & Footprint Optimizations
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'com.techpp.glass'

# Eliminate verbose and debug logging in release APK
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
