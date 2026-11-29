# Usługa Shizuku jest tworzona przez Shizuku po nazwie klasy (refleksja) w osobnym procesie.
-keep class pl.batterylens.privileged.ShellService { <init>(...); *; }
-keep class pl.batterylens.privileged.IShell { *; }
-keep class pl.batterylens.privileged.IShell$Stub { *; }
-keep class pl.batterylens.privileged.IShell$Stub$Proxy { *; }
# Enumy czytane po nazwie z ustawień (valueOf).
-keepclassmembers enum pl.batterylens.** { public static ** valueOf(java.lang.String); public static **[] values(); }
