# 入口类由 KSP 生成（META-INF/xposed/java_init.list 指向它），保留一切注解与入口
-keep class io.github.suyun95.entry.** { *; }
-keep class io.github.suyun95.hook.** { *; }
-keepattributes *Annotation*
