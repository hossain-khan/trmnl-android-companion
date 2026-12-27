# Design System: TRMNL Companion (Android)

**Source of Truth:** Extracted & synthesized from [`https://trmnl.com`](https://trmnl.com) (`lander_v2` + `system.css` + `trmnl-sans.css`) and adapted to **Android Material 3 & Material 3 Expressive** (`androidx.compose.material3`).

> **Rule for all contributors and coding agents:** Every new screen, component, overlay, or feature module in TRMNL Companion MUST follow this design guideline. Never hardcode colors (`Color(0xFF...)`) or ad-hoc font styles in feature/source modules - always consume `MaterialTheme.colorScheme`, `MaterialTheme.typography`, `MaterialTheme.shapes`, and the semantic tokens exposed by `:core:ui`.

---

## 1. Visual Theme & Atmosphere

TRMNL Companion should feel like the tactile, calm extension of a physical **TRMNL e-paper display** - **warm, editorial, paper-first, and unhurried**, never flashy or noisy.

- **Paper & Ink Tactility:** Light mode rests on warm archival paper tones (`#F2EFE9`, `#F6F4F0`) rather than sterile `#FFFFFF`, paired with soft charcoal ink (`#22201E`, `#3D3D3E`) instead of harsh `#000000`.
- **Restrained Brand Energy:** Signature **TRMNL Vermilion Orange (`#F8654B`)** is reserved for primary calls to action, active focus states, and key moments of delight - never flooded across backgrounds.
- **Editorial Clarity over Heavy Chrome:** Hierarchy comes from generous whitespace, crisp **1dp hairline dividers**, quiet tonal surface shifts ("paper wells"), and tabular numerals - not heavy drop shadows or busy gradients.
- **Calm Dark Mode:** Dark mode uses a grounded **near-black warm obsidian scale** (`#0F0F0E` → `#161615` → `#1E1D1C` → `#282726`) with warm cream ink (`#EFEBE4`), preserving low-glare evening readability.
- **Material 3 Expressive Motion:** Uses `MaterialExpressiveTheme` with `MotionScheme.expressive()` for tactile spring interactions (toggle switches, sync status transitions, pairing confirmation) while keeping layout structure serene and disciplined.
- **Sync-Companion Focus (No Duplicated Data Visualization):** This app's job is to pair, grant permissions, and reliably sync compact summaries - **not** to rebuild Health Connect or Digital Wellbeing charts on Android. Charts and rich telemetry visualizations belong on the **TRMNL e-paper display** (and inside the native apps that own the data). Keep the Android UI calm, uncluttered, and focused on clear status and trust.

---

## 2. Color Palette & Roles

### 2.1 Brand & Core Neutral Palette

| Descriptive Name | Hex | Source Token | Functional Role |
|---|---|---|---|
| **TRMNL Vermilion Orange** | `#F8654B` | `--orange` | Primary CTA fills, active indicators, brand accent |
| **Burnt Vermilion** | `#E05B44` | `--orange-6` | Pressed/high-contrast primary variant (WCAG AA on light paper) |
| **Deep Terracotta** | `#B23A26` | `--field-error` | High-contrast text links on light paper & field validation errors |
| **Warm Paper** | `#F2EFE9` | `--band-paper` | Primary light-mode screen background (`background` / `surface`) |
| **Elevated Paper Well** | `#F6F4F0` | `--well` / `--paper` | Raised card / container surface (`surfaceContainerLowest`) |
| **Archival Cream** | `#F6F1EA` | `--cream` | Secondary paper highlight & light text on dark hero panels |
| **Inset Paper Well** | `#EBE7DF` | `--well-on-paper` | Subtle tonal container on paper (`surfaceContainer`) |
| **Warm Bone** | `#E3E1DC` | `--bone` | Higher-contrast tonal surface (`surfaceContainerHigh`) |
| **Soft Stone** | `#D9D8D5` | `cta-split-img` | Highest tonal container & subtle disabled fills (`surfaceContainerHighest`) |
| **Charcoal Ink** | `#22201E` | `--icon-ink` / `ds-btn-ink` | Primary headings, icons, and high-contrast ink buttons (`secondary` on light) |
| **Graphite Body Ink** | `#3D3D3E` | `--ink` | Primary body copy (`onSurface` / `onBackground`) |
| **Muted Slate Ink** | `#5E5D5B` | `--ink-2` (78% ink) | Secondary copy, subtitles, descriptions (`onSurfaceVariant`) |
| **Warm Hairline** | `#48443E` (18% alpha) | `--hair` | Crisp 1dp borders, card outlines, and section rules (`outlineVariant`) |
| **Obsidian Floor** | `#0F0F0E` | `--dark-floor` | Deepest dark-mode backdrop (`surfaceContainerLowest` dark) |
| **Obsidian Canvas** | `#161615` | `--dark-band-a` | Primary dark-mode background (`background` / `surface` dark) |
| **Warm Charcoal Card** | `#1E1D1C` | `--dark-band-b` | Dark-mode cards & list containers (`surfaceContainer` dark) |
| **Elevated Dark Well** | `#282726` | `--dark-well` | Elevated dark-mode panels & sheets (`surfaceContainerHigh` dark) |
| **Warm Espresso Band** | `#322D28` | `--dark-top` | High-emphasis dark feature banners (e.g., paired display hero card) |
| **Warm Cream Ink** | `#EFEBE4` | `--dark-ink` | Primary text and icons in dark mode (`onSurface` dark) |

### 2.2 Locked Section Accent Tints (Data Source & Category Accents)

TRMNL's design system defines five muted, earthy section tints paired with **Charcoal Ink (`#22201E`)** icons/text - ideal for distinguishing `:source:*` modules (Health Connect, Screen Time, future AnkiDroid / Loop Habits) without clashing:

| Descriptive Name | Hex | Source Token | Suggested Companion Usage |
|---|---|---|---|
| **Warm Sand** | `#D9C3A0` | `--sec-sand` | Pairing / Device overview accent badge |
| **Soft Lavender** | `#CDC6DD` | `--sec-lavender` | `:source:screen-time` category / icon plate |
| **Dusty Rose** | `#D4B5A8` | `--sec-rose` | `:source:health-connect` heart/sleep icon plate |
| **Muted Sage** | `#B8B7A2` | `--sec-sage` | Background sync / schedule status plate |
| **Warm Clay** | `#CCA28F` | `--sec-clay` | Future drop-in sources / tertiary highlights |
| **Sage Code Plate** | `#DCE3D2` (Dark: `#232C26`) | `--code-plate` | 8-character pairing code display & payload preview blocks |

### 2.3 Semantic Status Ramp ("Line-and-Stop" Messaging)

Used for permission banners, sync status badges, and offline/revoked alerts:

| Status | Light Tint | Light Ink | Accent Rail | Dark Tint | Dark Ink |
|---|---|---|---|---|---|
| **Success** (Synced / Ready) | `#D8EDCE` | `#215513` | `#469633` | `#1F2E1B` | `#A7E095` |
| **Info** (Syncing / Guidance) | `#DFE6F3` | `#113CA1` | `#3674FF` | `#1C263B` | `#A9C4FF` |
| **Warning** (Permission Needed / Foreground Only) | `#EFE5CE` | `#594415` | `#C99A1E` | `#332B19` | `#F0CF7A` |
| **Error** (401 Unpaired / Sync Failed) | `#F7DFDB` | `#7A272B` | `#CF5054` | `#381E20` | `#FFB4AB` |

### 2.4 Material 3 `ColorScheme` Mapping Rules

- **Brand-First Default:** `TRMNLCompanionAppTheme` defaults to `dynamicColor = false` so the Warm Paper + Charcoal Ink + TRMNL Vermilion identity is consistent across all Android devices.
- **Primary Role:**
  - Light: `primary = #E05B44` (Burnt Vermilion - passes contrast cleanly with white `onPrimary = #FFFFFF` on buttons while staying unmistakably TRMNL Orange), `primaryContainer = #FDE2DC`, `onPrimaryContainer = #4A1208`.
  - Dark: `primary = #FF8A75` (Soft Vermilion for dark surfaces), `onPrimary = #3D0E06`, `primaryContainer = #8F2B1A`, `onPrimaryContainer = #FFDAD3`.
- **Secondary Role (Tactile Ink):**
  - Light: `secondary = #22201E` (Charcoal Ink), `onSecondary = #F6F1EA`, `secondaryContainer = #EBE7DF`, `onSecondaryContainer = #22201E`.
  - Dark: `secondary = #D9C3A0` (Warm Sand), `onSecondary = #272015`, `secondaryContainer = #322D28`, `onSecondaryContainer = #EFEBE4`.
- **Tertiary Role (Editorial Sage):**
  - Light: `tertiary = #4F5D4E`, `onTertiary = #FFFFFF`, `tertiaryContainer = #DCE3D2`, `onTertiaryContainer = #1C261B`.
  - Dark: `tertiary = #B8C9B4`, `onTertiary = #212E20`, `tertiaryContainer = #232C26`, `onTertiaryContainer = #DCE3D2`.
- **Surface Ladder:** Strictly map `surfaceContainerLowest` → `surfaceContainerHighest` to the Paper/Bone ladder (light) and Obsidian/Charcoal ladder (dark) so M3 tonal elevation feels like layered paper rather than gray fog.

---

## 3. Typography Rules

### 3.1 Font Family
- **Primary Typeface:** **TRMNL Sans** (open-source **SIL OFL 1.1** variable font, weights `100–900`, width `62.5%–125%`), bundled offline in `core/ui/src/main/res/font/trmnl_sans_variable.ttf` (license in `docs/licenses/TRMNL_SANS_OFL.txt`) and loaded via Compose `FontVariation.Settings` for TRMNL's exact weights (`330`, `380`, `540`, `600`, `700`).
- **Monospace Typeface:** System monospace / **JetBrains Mono** for 8-character pairing codes, device IDs, and diagnostic payload byte counts (`--mono`).

### 3.2 Editorial Weight & Tracking Character
TRMNL's typography is defined by **airy, lighter display headings** paired with **crisp, medium-weight interactive labels**:
- **Display & Large Headlines:** Regular-to-light weight (`FontWeight.Normal` / `330–400`), tight negative letter-spacing (`-0.5.sp` to `-1.5.sp`), compact line height (`1.08–1.15×`).
- **Section Titles & Card Headers:** Medium-to-semibold (`FontWeight.Medium` / `480–540`), slight negative tracking (`-0.2.sp`).
- **Body Copy:** Clean regular weight (`FontWeight.Normal` / `380–400`), generous line height (`1.45–1.55×`, `15.sp–16.sp`).
- **Buttons, Eyebrows & Badges:** Crisp medium (`FontWeight.Medium` / `540–560`), `13.sp–14.5.sp`.
- **Tabular Numerals (`fontFeatureSettings = "lnum, tnum"`):** Mandatory on all telemetry metrics (steps, sleep duration, screen time minutes, last-sync timestamps, payload byte sizes) so numbers align cleanly and never jitter during updates.

---

## 4. Component Stylings (Material 3 / Material 3 Expressive)

### 4.1 Buttons
- **Shape:** **Full pill-shaped** (`CircleShape` / `999dp` radius) across all primary, secondary, and outlined actions.
- **Primary CTA (`Button`):** TRMNL Vermilion (`primary`) fill with crisp white text and zero default shadow. Use sparingly - at most one primary vermilion button per screen (e.g., "Pair Display", "Grant Access", "Sync Now").
- **Secondary Ink Action (`FilledTonalButton` / Ink Button):** Charcoal Ink (`#22201E`) fill with Warm Paper (`#F6F1EA`) text on light mode, or Warm Charcoal (`surfaceContainerHigh`) on dark mode.
- **Outlined Action (`OutlinedButton`):** Transparent background with a crisp **1dp hairline border** (`outlineVariant`), pill-shaped.
- **Touch Targets:** Minimum `48dp` height for accessibility, horizontal padding `20dp`.

### 4.2 Cards & Paper Wells
- **Corner Roundness:** **Gently rounded corners (`12dp` medium, `16dp` large)** - never overly bubbly (`28dp+`) on dense list cards, and never razor-sharp (`0dp`).
- **Surface & Border:** Prefer flat **Outlined / Tonal Cards** (`surfaceContainerLowest` or `surfaceContainer`) with a **1dp hairline border** (`outlineVariant`) over elevated drop-shadow cards.
- **Hero Status Card (Pairing Card):** Uses a `TrmnlPaperCard` (`surfaceContainerLowest` + `1dp` `outlineVariant` border) anchored with the theme-aware vector **`TrmnlDisplayIllustration`** (minimalist TRMNL e-paper display frame drawn with Compose `Canvas`), status pill, and full-width pill CTA with a leading vector icon.
- **Source Cards (`Health Connect`, `Screen Time`):** Feature a **circular tinted vector icon badge** (`TrmnlSectionIconPlate`, `42dp` circle with `20dp` icon) tinted with the source's locked section color (Dusty Rose `#D4B5A8` for Health Connect, Soft Lavender `#CDC6DD` for Screen Time, Warm Sand `#D9C3A0` for Pairing/Display, Muted Sage `#B8B7A2` for Privacy/Retention) and a Charcoal Ink (`#22201E`) icon - never raw text monograms. Tappable cards include a quiet trailing chevron (`TrmnlChevronRight`).
- **Metric & Disclosure Rows:** Use a smaller `34dp`–`38dp` circular tinted vector icon badge (at `55%` tint alpha for dense list rows) paired with `1dp` `outlineVariant` `HorizontalDivider`s.
- **Collapsible Debug Payload (`TrmnlCollapsiblePayloadCard`):** Never show raw JSON expanded by default. Present a calm `"Verified on this phone"` summary with a neutral byte budget meter, a single-line key-value metric ledger, and a collapsible `"View exact JSON"` syntax-highlighted viewer.

### 4.3 Status Banners ("Line-and-Stop" Pattern)
- Modeled directly on TRMNL's `msg-*` component:
  - Soft tinted background (`Success` / `Info` / `Warning` / `Error` tint), `12dp` rounded corners, and a **3dp left accent rail** in the matching rail color.
  - Used for permission rationale callouts, "Foreground-only sync" notices, and "Token revoked - re-pair needed" alerts.

### 4.4 Inputs & Forms
- **Text Fields (`OutlinedTextField`):** `12dp` rounded corners, crisp `1dp` hairline unfocused border (`outlineVariant`), transitioning smoothly (`150ms` ease) to a `2dp` TRMNL Vermilion (`primary`) focused border.
- **Pairing Code Input / Display:** Uses `Sage Code Plate` (`#DCE3D2` light / `#232C26` dark) container with monospace uppercase letters and generous letter-spacing (`2.sp`).

### 4.5 Navigation & Chrome
- **Top App Bar (`TopAppBar` / `LargeTopAppBar`):** Blends seamlessly into the Warm Paper (`background`) canvas. Always use `TrmnlBackIconButton` (vector `ic_arrow_back` drawable) for back navigation - never literal `"← Back"` text. Use clean vector icon actions (e.g., `ic_shield` for Privacy) where appropriate.
- **Iconography (`:core:ui/src/main/res/drawable/`):** Prefer lean single-color XML vector drawables (`24dp` viewport, tinted at call site via `MaterialTheme.colorScheme.*` or `TrmnlTheme.extendedColors.sectionIconInk`) rather than pulling in large icon packs.
- **Live Status Refresh:** Screens showing OS permission state (including `DashboardScreen` and `ScreenTimeSettingsScreen`) must refresh on `Lifecycle.Event.ON_RESUME` so badges update immediately when returning from system Settings.
- **Edge-to-Edge:** Full edge-to-edge drawing with `enableEdgeToEdge()`, respecting status bar, navigation bar, and IME insets on every screen.

---

## 5. Layout Principles

- **4dp / 8dp Spatial Rhythm:**
  - Screen horizontal margins: `16dp` on phones (`24dp` on tablets/expanded windows).
  - Vertical spacing between major sections: `24dp`.
  - Spacing between sibling cards in a list: `12dp`.
  - Internal card padding: `16dp` (or `20dp` for hero/disclosure cards).
- **Calm Information Density:**
  - Each screen should have **one clear primary action** and scannable key-value rows (inspired by TRMNL's "stat ledger" pattern: label left, tabular value right, separated by `1dp` hairlines).
- **Disclosure-First Flows:**
  - Before invoking any sensitive OS dialog (Health Connect permissions, Usage Access settings), present a dedicated, calm in-app disclosure card explaining *what* is read, *why* it's needed, and *what is never collected* (no ads, no raw notifications, < 2 KB daily summaries).
- **Adaptive Ready:**
  - Constrain primary content width to `600dp` centered on tablets/foldables so forms and source lists never stretch awkwardly across wide screens.

---

## 6. Checklist Before Merging Any UI Screen

- [ ] Uses `MaterialTheme.colorScheme.*`, `MaterialTheme.typography.*`, and `MaterialTheme.shapes.*` - zero hardcoded hex colors in `:feature:*` or `:source:*`.
- [ ] Tested visually in both **Light (Warm Paper)** and **Dark (Obsidian)** modes.
- [ ] All numeric metrics use tabular numerals (`tnum, lnum`).
- [ ] Cards use `12dp`/`16dp` corners + `1dp` `outlineVariant` borders rather than heavy shadows.
- [ ] Primary actions use pill-shaped buttons (`CircleShape`) with at most one vermilion primary CTA per screen.
- [ ] Uses crisp vector icons (`TrmnlSectionIconPlate`, `TrmnlBackIconButton`, `TrmnlChevronRight`) - no text monograms or literal `"← Back"` labels.
- [ ] No duplicated data charts/visualizations; any diagnostic JSON preview is collapsed by default (`TrmnlCollapsiblePayloadCard`).
- [ ] Uses `@TrmnlScreenPreviews` (screens) or `@TrmnlComponentPreviews` (shared components) and passes `./gradlew :app:verifyRoborazziDebug` (or updates Linux baselines via the **Record Roborazzi Snapshot Baselines** workflow).
- [ ] Edge-to-edge safe (`Scaffold` innerPadding + `imePadding()` on forms).
