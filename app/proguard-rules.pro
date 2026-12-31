# SecureMail keeps release builds unminified. If minification is enabled later,
# keep the BouncyCastle lightweight provider and protocol data classes.
-keep class org.bouncycastle.** { *; }
