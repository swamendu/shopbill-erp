# Keep readable crash reports even though names are obfuscated
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Barcode scanning uses reflection to launch its activity
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Our model classes are plain data; keeping the package tidy costs nothing
-keepclassmembers class com.shopbill.erp.data.** { *; }
