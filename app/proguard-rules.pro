# JNI bridge for native Rust calc_core (libcalc_core.so)
-keep class com.ahmed.calculus.RustCore { *; }

# Chaquopy embedded Python runtime & bridge
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**

# JLatexMath Android & core TeX engine (uses reflection & resource lookup for fonts/symbols)
-keep class ru.noties.jlatexmath.** { *; }
-keep interface ru.noties.jlatexmath.** { *; }
-keep class org.scilab.forge.jlatexmath.** { *; }
-keep interface org.scilab.forge.jlatexmath.** { *; }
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
