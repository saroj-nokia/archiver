# 7-Zip-JBinding calls back into these classes from native code
-keep class net.sf.sevenzipjbinding.** { *; }
# Shizuku starts this service by class name
-keep class dev.saroj.archiver.ExecService { *; }
-keep class dev.saroj.archiver.IExec { *; }
-keep class dev.saroj.archiver.IExec$Stub { *; }
-keep class rikka.shizuku.** { *; }
