# JNI bridge for native Rust calc_core (libcalc_core.so)
-keep class com.ahmed.calculus.RustCore { *; }

# Chaquopy embedded Python runtime & bridge
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**

# JLatexMath Android & core TeX engine: targeted rules for reflection & XML parser entry points
-keep class ru.noties.jlatexmath.JLatexMathAndroid {
    public static void init(android.content.Context);
    public static java.io.InputStream getResourceAsStream(java.lang.String);
}
-keep class ru.noties.jlatexmath.JLatexMathDrawable {
    public static ru.noties.jlatexmath.JLatexMathDrawable$Builder builder(java.lang.String);
}
-keep class ru.noties.jlatexmath.JLatexMathDrawable$Builder {
    public *;
}
-keep class ru.noties.jlatexmath.awt.Color {
    public static final ru.noties.jlatexmath.awt.Color *;
}
-keep class org.scilab.forge.jlatexmath.DefaultTeXFontParser {
    public <init>(...);
}
-keep class org.scilab.forge.jlatexmath.TeXFormula {
    public <init>(...);
    public <methods>;
}
-keep class org.scilab.forge.jlatexmath.TeXConstants {
    public static final int *;
}
-keep class org.scilab.forge.jlatexmath.MacroInfo {
    public <init>(...);
}
-keep class org.scilab.forge.jlatexmath.NewCommandMacro {
    public <init>();
    public java.lang.String executeMacro(org.scilab.forge.jlatexmath.TeXParser, java.lang.String[]);
}
-keep class org.scilab.forge.jlatexmath.PredefinedTeXFormulas {
    <clinit>();
}
-keep interface org.scilab.forge.jlatexmath.AlphabetRegistration {
    public java.lang.Object getPackage();
}
-keep class * implements org.scilab.forge.jlatexmath.AlphabetRegistration {
    public <init>();
    public java.lang.Object getPackage();
}
-dontwarn ru.noties.jlatexmath.**
-dontwarn org.scilab.forge.jlatexmath.**
-dontwarn java.awt.**
-dontwarn javax.swing.**

# Preserve no-arg ViewModel constructors for Compose viewModel() factory
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>();
}

# Preserve persisted settings enums (stored by name in SettingsRepository)
-keepclassmembers enum com.ahmed.calculus.core.settings.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
