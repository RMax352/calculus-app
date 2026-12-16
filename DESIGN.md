# DESIGN.md — d/dx M3E (Offline Scientific & Graphing Calculator)

## 1. Visual Theme and Atmosphere

- **Surface Lightness & Polarity:** Dark-first scientific instrument aesthetic anchored on Deep Forest Emerald (`#01140D` background, `#011A11` primary surface, `#003320` brand seed), with first-class support for Light Emerald (`#F6FBF7`), True OLED (`#000000` pure black surfaces with `#222228` hairline borders), and Android 12+ Dynamic Color.
- **Layout Density:** High-utility engineering ergonomics with zero decorative clutter. Touch targets are sized for one-handed mobile precision (`>= 48dp` key height), zero horizontal scrolling in the keypad, and generous breathing room around rendered LaTeX equations.
- **Color Temperature:** Cool deep forest emerald neutrals paired with a single warm amber-copper action accent (`#FFA451` dark / `#B45309` light) reserved exclusively for the primary evaluate (`=`) action and active highlights.
- **Visual Intent:** Tactile Material 3 Expressive (`MotionScheme.expressive()`) calculator and engineering workbench built 100% natively in Kotlin and Jetpack Compose (zero WebView). Equations are typeset offline via `JLaTeXMath-Android` rather than plain monospace ASCII.

## 2. Color Palette and Roles

### Primary Foundation (Deep Forest Emerald Dark Mode)
- **Void Forest (`#01140D`)**: Root screen background (`background`) and deepest canvas backdrop.
- **Deep Pine Surface (`#011A11`)**: Primary elevated surface (`surface`), keypad bed, and bottom sheet container.
- **Obsidian Emerald (`#00100A`)**: Lowest surface container (`surfaceContainerLowest`) for recessed display wells and graph plot frames.
- **Forest Slate (`#113F2B`)**: Surface variant (`surfaceVariant`) for secondary chips, tab tracks, and scientific drawer containers.
- **True OLED Pitch (`#000000`)**: Pure black surface override in `TRUE_OLED` mode, paired with Hairline Slate (`#222228`) subtle borders (`1dp`).

### Accent and Interactive
- **Mint Phosphor (`#82E6BA`)**: Primary interactive accent (`primary`) for active tabs, LaTeX highlights, trace cursors, and primary buttons (`onPrimary: #003823`).
- **Deep Emerald Pill (`#065639`)**: Primary container (`primaryContainer`) for selected segmented controls, active keypad tabs, and primary badges (`onPrimaryContainer: #A7FAD4`).
- **Sage Mist (`#AED0BE`)**: Secondary interactive tone (`secondary`) and secondary container (`#0D442E`, `onSecondaryContainer: #CDEEE0`) for operator keys and tool category headers.
- **Solar Amber (`#FFA451`)**: Signature tertiary and `=` evaluate button container (`equalContainer`, `onEqualContainer: #2B1300`, pressed state `#FFB974`; Light mode `#B45309` with `#FFFFFF` label).

### Typography Hierarchy
- **Frost Mint (`#E3F2EA`)**: High-contrast primary text and LaTeX foreground (`onBackground`, `onSurface`).
- **Muted Lichen (`#B5CFC1`)**: Secondary labels, step rule subtitles, and axis annotations (`onSurfaceVariant`).
- **Soft Sage Outline (`#8A938C`)**: Gridlines, dividers, and inactive icon states (`outline`).

### Functional Status States
- **Engine Ready Green (`#4ADE80` dark / `#16A34A` light)**: SymPy/Chaquopy ready indicator (`sympyReady`) and mathematical verification success banners.
- **Engine Warming Amber (`#FBBF24` dark / `#D97706` light)**: Async initialization indicator (`sympyLoading`).
- **Signal Coral (`#FFB4AB` dark / `#BA1A1A` light)**: Syntax or domain error banners (`error`, `onError: #690005`).

## 3. Typography Rules

- **Primary Sans-Serif (`Inter` / Android `FontFamily.SansSerif`):** Clean geometric sans-serif with OpenType tabular numerals (`fontFeatureSettings = "tnum"`) enforced on all displays, value tables, and numeric keypad labels to prevent horizontal jitter during live evaluation.
- **Math & Code (`JLaTeXMath` + `JetBrains Mono`):** Offline Computer Modern TeX typesetting for all mathematical expressions, step-by-step derivations, and verification banners; monospace reserved only for raw technical identifiers or coordinate readouts.
- **Type Scale (scalable from `0.85x` to `1.30x` via `fontScale` setting):**
  - `displayLarge`: `38sp`, `SemiBold (600)`, `lineHeight: 44sp`, `letterSpacing: -0.4sp`, `tnum` (primary numeric result).
  - `displayMedium`: `32sp`, `SemiBold (600)`, `lineHeight: 38sp`, `letterSpacing: -0.2sp`, `tnum` (secondary readout).
  - `displaySmall`: `26sp`, `Medium (500)`, `lineHeight: 32sp`, `tnum`.
  - `headlineMedium` (`h1`): `22sp`, `SemiBold (600)`, `lineHeight: 28sp` (screen titles & modal headers).
  - `headlineSmall` (`h2`): `19sp`, `SemiBold (600)`, `lineHeight: 25sp` (section headers).
  - `titleLarge` (`h3`): `18sp`, `SemiBold (600)`, `lineHeight: 24sp`.
  - `titleMedium` (`h4`): `16sp`, `SemiBold (600)`, `lineHeight: 22sp` (step rule titles, tool card titles).
  - `titleSmall` (`h5`): `14sp`, `Medium (500)`, `lineHeight: 20sp`.
  - `bodyLarge`: `16sp`, `Regular (400)`, `lineHeight: 22sp` (Feynman didactic explanations).
  - `bodyMedium`: `14sp`, `Regular (400)`, `lineHeight: 20sp` (tool descriptions, settings summaries).
  - `bodySmall`: `12.5sp`, `Regular (400)`, `lineHeight: 17sp` (captions, hints).
  - `labelLarge`: `14sp`, `SemiBold (600)`, `lineHeight: 20sp`, `tnum` (buttons, segmented tabs).
  - `labelMedium`: `12.5sp`, `Medium (500)`, `lineHeight: 16sp`, `tnum` (keypad micro-hints, table cells).
  - `labelSmall`: `11sp`, `Medium (500)`, `lineHeight: 14sp` (long-press variant indicators).

## 4. Component Stylings

- **Keypad Keys (`MathKeypad`):** Rounded squircle and pill buttons (`16dp` to `24dp` radius, `ROUND_TWELVE` visual family), `4dp`–`6dp` inter-key gap, subtle tonal elevation separating digits (`surfaceContainerHigh`), operators (`secondaryContainer`), scientific drawer (`surfaceContainer`), and the Solar Amber `=` key (`equalContainer`). Long-press variants display a subtle top-right micro-label (`labelSmall`, `0.65` alpha) and open a floating tonal popup.
- **Didactic Step Cards (`StepsBottomSheet`):** `20dp` rounded `Surface` cards (`surfaceContainerLow`) with `16dp` internal padding, `1dp` `subtleBorder`, numbered pill badge (`primaryContainer`), rule title (`titleMedium`), formula + substitution rendered via `LatexView`, and plain-language Feynman explanation (`bodyLarge`). Top segmented toggle switches seamlessly between `Didático` and `Resumido`.
- **Engineering Tool Cards (`ToolsScreen`):** 2-column M3E grid cards (`16dp` radius, `14dp` padding, `surfaceContainerLow`) with leading tonal icon container (`primaryContainer`), concise title, and 1-line capability hint. Preceded by a pill-shaped instant search bar (`28dp` radius).
- **Graph Canvas & Controls (`GraphScreen`):** Full-bleed dark coordinate plane (`surfaceContainerLowest`) with crisp emerald/amber curves rendered from Rust `libcalc_core.so`, floating tonal action pills (`24dp` radius) for mode (`Explícita | Polar | Paramétrica | Implícita`), Table of Values sheet, and PNG export.
- **Navigation & Top Bar:** Compact `56dp` top bar with angle mode pill (`DEG`/`RAD`/`GRAD`), SymPy readiness dot, and 1-tap `ShowChart` (Graph) and `Build` (Tools) icon buttons alongside Navigation Drawer / Settings access.

## 5. Layout Principles

- **Base Spacing Unit:** `4dp` micro-grid with `8dp` / `12dp` / `16dp` primary rhythm.
- **Screen Margins:** `16dp` horizontal safe padding on content screens (`ToolsScreen`, `SettingsScreen`, `StepsBottomSheet`); `8dp`–`12dp` compact padding on `MathKeypad` to maximize thumb reach on mobile viewports (`360dp`–`430dp` width).
- **Vertical Rhythm:** `12dp` between stacked cards, `20dp` between category sections, `8dp` between display expression and live preview.
- **Zero-Scroll Keypad Rule:** The calculator screen fits display + 3-tab `2×5` scientific drawer (`Álgebra | Trig | Cálculo`) + primary numeric pad inside a single mobile viewport with zero horizontal scrolling.
- **Responsive Breakpoints:** Compact phone (`< 600dp`, primary target, 2-column tool grid, modal bottom sheets) and expanded tablet/landscape (`>= 600dp`, 3-column tool grid, side-by-side display/graph potential).

## 6. Stitch Generation Notes

- **Atmosphere Keywords:** Deep forest emerald (`#003320`), Material 3 Expressive, tactile scientific instrument, high-contrast dark OLED, crisp offline LaTeX typography, warm solar amber (`#FFA451`) accent, zero clutter, tabular numerals.
- **Canonical Palette Summary:** Background `#01140D`, Surface `#011A11`, Primary `#82E6BA`, Primary Container `#065639`, Secondary `#AED0BE`, Tertiary / Equals `#FFA451`, Text `#E3F2EA`, Muted Text `#B5CFC1`.
- **Prompt Examples for Future Screens:**
  1. *"Mobile Material 3 Expressive dark emerald (`#011A11`) scientific calculator screen with `#82E6BA` mint accents, warm `#FFA451` equals pill button, crisp LaTeX equation display at top, and zero-scroll 3-tab scientific drawer (`Algebra | Trig | Calculus`) above a clean 4-column numeric keypad."*
  2. *"Mobile Material 3 Expressive modal bottom sheet on Deep Forest Emerald (`#01140D`) showing a Feynman-style step-by-step calculus derivation with `Didactic | Summary` segmented toggle, numbered `#065639` badges, native LaTeX equations, green `#4ADE80` verification card, and offline PDF export button."*
  3. *"Mobile Material 3 Expressive interactive graphing calculator canvas on `#00100A` with crisp `#82E6BA` implicit curve `x^2 + y^2 = 9`, 1:1 square grid aspect ratio, floating mode pills, parameter sliders, and tabular-numeral coordinate trace readout."*
