# Keep readable crash reports even though names are obfuscated
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Barcode scanning uses reflection to launch its activity
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Nothing in this app is looked up by name, so the data and PDF layers are
# deliberately NOT kept: they are the part worth hiding.
