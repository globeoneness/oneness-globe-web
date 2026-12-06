# Shizuku starts this class by name in its own process.
-keep class com.permguard.shizuku.PrivilegedService { <init>(...); *; }
-keep class com.permguard.IPrivilegedService** { *; }
