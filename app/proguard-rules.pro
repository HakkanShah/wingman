# SQLCipher looks these classes up from native code.
-keep class net.zetetic.database.** { *; }

# The source is public, so there is nothing to hide, and a report with real names can be read.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
