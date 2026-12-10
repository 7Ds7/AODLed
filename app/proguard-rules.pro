# Shrink and optimise only: the source is public and stack traces in issues stay readable
-dontobfuscate

# Shizuku creates its user service by name, in its own process
-keep class com.binaryunit.aodled.shizuku.GrantService { <init>(...); }
