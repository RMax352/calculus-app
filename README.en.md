<p align="center">
  <a href="README.md">Português (pt-BR)</a> | <strong>English</strong>
</p>

<h1 align="center">d/dx M3E (Experimental Fork)</h1>

<p align="center">
  <strong>100% Offline Scientific, Symbolic & Graphing Calculator for Android</strong><br>
  Jetpack Compose Material 3 Expressive + Rust (JNI) + SymPy (Chaquopy) + Native JLaTeXMath
</p>

<p align="center">
  <a href="https://github.com/RMax352/calculus-app/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/RMax352/calculus-app?include_prereleases&color=003320"></a>
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/license-MIT-blue"></a>
  <img alt="Android ARM64" src="https://img.shields.io/badge/Android-ARM64%20(API%2024%2B)-3ddc84">
  <img alt="No Internet Permission" src="https://img.shields.io/badge/INTERNET%20permission-none-success">
  <img alt="Stack" src="https://img.shields.io/badge/Kotlin%20Compose%20%7C%20Rust%20%7C%20SymPy-003320">
</p>

> [!IMPORTANT]
> **Experimental Project & Attribution:** This repository is a **personal experimental project** by Ruan Max Santos Góis, built as a fork and architectural rebuild based on the original [**d/dx** (`Abohamada24/calculus-app`)](https://github.com/Abohamada24/calculus-app) project (MIT License). The embedded Python/SymPy symbolic engine builds directly on the upstream project; the entire UI, Rust numerical/graphing core, pedagogical step-by-step layer (`pedagogy.py`), native LaTeX rendering, and Jetpack Compose Material 3 Expressive architecture were rebuilt from scratch in this fork.

<p align="center">
  <a href="https://github.com/RMax352/calculus-app/releases/latest">
    <img alt="Download APK (ARM64)" src="https://img.shields.io/badge/DOWNLOAD%20APK-Android%20ARM64%20(20.53%20MB)-003320?style=for-the-badge" height="48">
  </a>
</p>

<p align="center">
  <sub>Current release: <code>v2.4.0-compose-m3e</code> (<code>versionCode 340</code>). No ads, no telemetry, and zero <code>android.permission.INTERNET</code> in the manifest.</sub>
</p>

---

## Real Device Screenshots

All screenshots below were captured directly from `v2.3.0-compose-m3e` running on a physical ARM64 Android phone (no mockups or browser renders).

<p align="center">
  <img src="docs/screenshots/v23_calc_keypad.png" width="210" alt="Scientific calculator and 3-tab M3E keypad in native LaTeX">
  <img src="docs/screenshots/v23_steps_didactic.png" width="210" alt="Feynman-style didactic steps rendered in native LaTeX">
  <img src="docs/screenshots/v23_tools_hub.png" width="210" alt="Categorized Engineering Tools Hub with 15 tools">
  <img src="docs/screenshots/v23_graph_implicit.png" width="210" alt="Implicit F(x,y)=0 graph computed in Rust via Marching Squares with 1:1 lock">
</p>

1. **Scientific Calculator & 3-Tab M3E Keypad:** Opens directly into a scientific calculator with a zero-horizontal-scroll keypad, fixed `2×5` drawer across 3 tabs (`Algebra | Trig | Calculus`), symbolic keys and micro-hints rendered in native LaTeX, `<` `>` cursor keys, long-press variants, and 1-tap shortcuts to Graph and Tools.
2. **Didactic Step-by-Step Engine (Feynman Mode):** Switch between `Didactic` and `Summary` modes, with pure LaTeX problem headers, rule formulas, explicit substitutions, plain-language explanations (`pt-BR` and `en`), answer verification, and offline PDF export.
3. **Engineering Tools Hub (15 Tools):** Instant search and 4 categorized 2-column card sections with inline LaTeX notation covering Calculus, Linear Algebra/Vectors, Mechanics/Engineering, and ODEs/Transforms/Statistics.
4. **Rust Graphing Engine:** Explicit, polar, parametric, and implicit (`F(x,y) = 0` via Marching Squares in `libcalc_core.so`) plots with `1:1` aspect lock, LaTeX presets/equations, pinch-to-zoom, trace cursor, value table, and PNG export.

---

## What Changed Compared to Upstream `d/dx`

| Layer | Upstream `d/dx` (`Abohamada24/calculus-app`) | Experimental Fork (`RMax352/calculus-app` v2.4.0) |
| :--- | :--- | :--- |
| **User Interface** | Single WebView (`index.html` + JS) | 100% native **Kotlin + Jetpack Compose Material 3 Expressive** (seed `#003320`, Light, Dark, True OLED, Dynamic Color) |
| **LaTeX Rendering** | KaTeX + MathLive inside WebView | Native offline **JLaTeXMath-Android** with async initialization and LRU bitmap cache |
| **Math Input** | MathLive WebView input | Typed **`ExprBuffer`** (`MathNode`) deterministically generating `toLatex()`, `toRustExpr()`, and `toSympyCmd()` |
| **Numerics & Graphing** | JavaScript / Python | Native **Rust (`libcalc_core.so` via JNI)**: scalar evaluator (`DEG/RAD/GRAD`, `!`, `%`), adaptive 2D with discontinuity detection, polar, parametric, **implicit Marching Squares**, 3D, and Control (Bode, Nyquist, RK4 Phase Portrait) |
| **Step-by-Step** | Compact rule output | New **`pedagogy.py`** layer integrated with `api.py`: produces `problemLatex`, `formulaLatex`, `substitutionLatex`, `verificationLatex`, and layman explanations with zero Arabic leakage in `pt-BR`/`en` |
| **Tools Organization** | Separate tabs | Categorized **Engineering Hub** with instant search and 15 verified tools |
| **APK Size & Privacy** | ~30 MB APK, no `INTERNET` | **20.53 MB** with R8 (`minifyEnabled` + `shrinkResources`) + Baseline Profile, **0** `INTERNET` permissions, **0** `WebView` usage |

---

## Architecture Overview

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the full technical design and the post-mortem on why the earlier WebView/Vite/MathLive prototype was replaced by native Jetpack Compose.

- **UI Layer (`app/src/main/java/.../ui/`):** Jetpack Compose M3E, `ExprBuffer`, `LatexView`, `MathKeypad`, `StepsBottomSheet`, `GraphCanvas`, `ToolsScreen`, `SettingsScreen`.
- **Rust Core (`rust/calc-core/`):** `scalar.rs`, `graph2d.rs` (including Marching Squares), `graph3d.rs`, `control.rs`, `jni_bridge.rs`.
- **Symbolic & Pedagogical Engine (`app/src/main/python/`):** Chaquopy Python 3.10 + SymPy 1.12 (`api.py`, `engine.py`, `odes.py`, `pedagogy.py`, and specialized modules).

---

## Installation (Prebuilt Android APK)

1. Open the [latest Release](https://github.com/RMax352/calculus-app/releases/latest) and download `calculus-m3e-v2.4.0-arm64.apk` (`20.53 MB`).
2. *(Optional)* Verify the SHA-256 checksum against `SHA256SUMS.txt`:
   ```text
   cd3f3542218f1a519e5ed2a880c031dc4541103fa93f865b24fe3d02b1226509  calculus-m3e-v2.4.0-arm64.apk
   ```
3. Open the downloaded `.apk` on your Android device and allow installation from your file manager/browser if prompted.

> [!NOTE]
> Prebuilt releases fall back to **debug signing** when no release keystore is configured (not a Play Store build). To sign a release APK with your own keystore, supply `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` via Gradle properties or environment variables (see below). The app declares zero `android.permission.INTERNET` and works 100% offline.

---

## Building from Source

Requirements: JDK 17, Android SDK (API 35 compile / 34 target / 24 min) + NDK, Rust toolchain (`aarch64-linux-android` + `cargo-ndk`), Gradle 8.7+.

Gradle runs `verifyRustJniLibs` before JNI packaging and fails fast if `app/src/main/jniLibs/<abi>/libcalc_core.so` is missing for any ABI listed in `-Pabis` (default: `arm64-v8a`).

```bash
# Option A: Build Rust JNI library manually, then assemble Release APK
cd rust/calc-core
cargo ndk -t arm64-v8a -o ../../app/src/main/jniLibs build --release --features android
cd ../..
gradle assembleRelease -Pabis=arm64-v8a

# Option B: Let Gradle invoke cargo-ndk automatically via buildRustCore
gradle assembleRelease -Pabis=arm64-v8a -PbuildRust=true
```

### Release Signing (Optional)

If release signing credentials are not provided, `assembleRelease` falls back to `signingConfigs.debug` with a warning. To sign with a release keystore (and fail the build if credentials are missing), pass Gradle properties (`-P...`) or matching environment variables along with `-PrequireReleaseSigning=true`:

```bash
gradle assembleRelease -Pabis=arm64-v8a \
  -PrequireReleaseSigning=true \
  -PRELEASE_STORE_FILE=path/to/release.keystore \
  -PRELEASE_STORE_PASSWORD=*** \
  -PRELEASE_KEY_ALIAS=release \
  -PRELEASE_KEY_PASSWORD=***
```

### Running Tests
```bash
# Rust core tests (68 tests)
cd rust && cargo test --release

# Python 3.10 syntax check + symbolic/pedagogy suites
cd ../app/src/main/python
python3 -c "import ast, glob; [ast.parse(open(f).read(), f, feature_version=(3,10)) for f in glob.glob('*.py')]; print('AST 3.10 OK')"
PYTHONPATH=. python3 ../../../../tests/pedagogy_suite.py
PYTHONPATH=. python3 ../../../../tests/valid_suite.py
PYTHONPATH=. python3 ../../../../tests/step_suite.py
PYTHONPATH=. python3 ../../../../tests/ode_suite.py
PYTHONPATH=. python3 ../../../../tests/laplace_suite.py

# Kotlin JVM unit tests (329 tests)
cd ../../../..
./gradlew :app:testDebugUnitTest
```

---

## Honest Status & Known Limitations

- **Verified suites & device check:** `68/68` Rust tests (`cargo test --release`), `23/23` fast-tier Python 3.10 AST/SymPy suites, green Kotlin JVM unit tests (`329` `@Test` methods), Android Lint, Baseline Profile compile, and `aapt2` offline audit in CI (`52013826447`). APK `calculus-m3e-v2.4.0-arm64.apk` (`versionCode 340`, `20.53 MB`) built via Colab CLI and verified on a physical `SM-A556E` (Android 17, `PID=10069`) with zero app errors in `logcat` under R8 and visual checks of Calculator, Graph 2D (`sin(x)`), Tools Hub, and Settings.
- **Cold-start latency:** 3 real-device `am start -W` runs of `v2.4.0-compose-m3e` on `SM-A556E` averaged `563 ms` (`713 ms`, `514 ms`, `463 ms`), down `-53 ms` (`-8.6%`) from `616 ms` in `v2.3.0` and `-249 ms` from `812 ms` in `v2.1.0`, still above the internal `< 450 ms` target.
- **ABI:** Prebuilt release targets `arm64-v8a` only; other architectures require building from source.
- **Languages:** The native Compose UI and pedagogical layer currently support `pt-BR` and `en`.

---

## License

MIT License. See [`LICENSE`](LICENSE). Original project copyright (c) 2026 Abohamada24; experimental fork modifications copyright (c) 2026 Ruan Max Santos Góis.
