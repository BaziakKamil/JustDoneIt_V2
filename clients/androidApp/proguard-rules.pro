# R8 / ProGuard rules for JustDoneIt Android release builds (isMinifyEnabled = true, isShrinkResources = true).

# Preserve line numbers and hide original source filenames for obfuscation-safe stacktraces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip verbose, debug, and info Android Log calls from release bytecode.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve proprietary copyright notice in obfuscated release bytecode.
-keep class pl.kamilbaziak.justdoneit.AppCopyrightNotice {
    public static final java.lang.String AUTHOR;
    public static final java.lang.String NOTICE;
}

# Consumer ProGuard rules for kotlinx-serialization, navigation-compose, Ktor, OkHttp,
# Koin, Tink, and DataStore are bundled automatically by those dependencies.
