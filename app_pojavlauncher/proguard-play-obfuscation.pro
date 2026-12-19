# First Play candidate: rename only. Resource shrinking also stays disabled in Gradle.
-dontshrink
-dontoptimize

# These packages own Battly's persisted models, JNI callbacks, XML and plugin
# interfaces. Start by renaming eligible dependencies, not these contracts.
-keep class net.kdt.pojavlaunch.** { *; }
-keep class com.ipaulpro.afilechooser.** { *; }
-keep class com.kdt.mcgui.** { *; }
-keep class com.kdt.pickafile.** { *; }
-keep class com.oracle.dalvik.** { *; }
-keep class org.lwjgl.** { *; }
-keep class org.libsdl.** { *; }
-keep class dev.horizon.** { *; }
-keep class net.burningtnt.terracotta.** { *; }

-keepattributes SourceFile,LineNumberTable

# OptiFine uses HtmlCleaner's HTML tree, not its Ant task or JDOM's StAX/XPath adapters.
-dontwarn org.apache.tools.ant.BuildException
-dontwarn org.apache.tools.ant.Task
-dontwarn javax.xml.stream.**
-dontwarn org.jaxen.**
