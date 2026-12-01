# Configuration guide

Everything an owner normally changes is in the files below. "Rebuild" means run
`build-release.bat` (or `run-dev.bat`) again; "Runtime" means the user changes it in the app
and it is remembered across restarts and updates.

## 1. Identity and build (rebuild; controlled changes)

File: `app/build.gradle.kts`

| Setting | Value | Notes |
|---|---|---|
| `applicationId` / `namespace` | `com.vislupus.toolbox` | Permanent after the first signed release |
| `versionCode` / `versionName` | `5` / `1.3.1` | Raise `versionCode` for every distributed build |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 35 / 35 | Android 8.0+ |
| Release shrinking | R8 full mode + resource shrinking | Do not disable; keep rules go in `app/proguard-rules.pro` |
| ABI | none (pure Kotlin, no `.so`) | The APK runs on every ABI |

Toolchain pins: `build.gradle.kts` (AGP 8.7.3, Kotlin 2.1.20),
`gradle/wrapper/gradle-wrapper.properties` (Gradle 8.11.1). Optional machine paths:
`build-local.bat`. Release key, password and fingerprint: the `signing` folder, created
automatically (see README, "Signing").

## 2. Behaviour defaults (rebuild)

File: `app/src/main/java/com/vislupus/toolbox/config/AppConfig.kt` - the single source of
truth for defaults, allowed values and ranges. Each constant is documented in place.

| Group | Constants | Unit / range |
|---|---|---|
| UI refresh | `UI_TEXT_INTERVAL_MS` (120), `GRAPH_POINTS` (240) x `GRAPH_BUCKET_MS` (250) = 60 s of graph | ms |
| Gauges | `METAL_GAUGE_MAX_UT`, `LUX_GAUGE_MAX`, `VIBRATION_GAUGE_MAX`, `NET_GAUGE_MAX_MBPS` | value at which the arc is full |
| Defaults | `DEFAULT_THEME`, `DEFAULT_LANGUAGE`, `DEFAULT_ACCENT`, `DEFAULT_TEXT_SCALE`, `DEFAULT_SPEED_UNIT`, `DEFAULT_KEEP_SCREEN_ON` | must be one of the matching list |
| Choice lists | `THEMES`, `LANGUAGES`, `ACCENTS`, `TEXT_SCALES`, `SPEED_UNITS` | see section 5 before adding entries |
| Metal detector | `METAL_THRESHOLD_*`, `BEEP_*` | µT; volume 0-100; ms |
| Level / plumb | `TILT_FILTER_ALPHA` (0-1), `LEVEL_TOLERANCE_DEG`, `LEVEL_RANGE_DEG`, `LEVEL_FLAT_Z_FRACTION` (0-1), `LEVEL_ZERO_LIMIT_DEG` | degrees |
| Light meter | `LUX_FACTOR_*`; `LUX_PER_WM2_SUNLIGHT` (120), `LUX_PER_PPFD_SUNLIGHT` (54) | multiplier; lx per W/m²; lx per µmol/m²/s (daylight estimates) |
| Sound meter | `SOUND_SAMPLE_RATE`, `SOUND_WINDOW_MS`, `SOUND_BASE_OFFSET_DB`, `SOUND_CAL_*`, `SOUND_GRAPH_*` | Hz; ms; dB |
| Vibration | `VIBRATION_GRAVITY_ALPHA` (0-1), `VIBRATION_PEAK_HOLD_MS` | ms |
| Compass | `COMPASS_FILTER_ALPHA` (0-1), `COMPASS_TRUE_NORTH_DEFAULT` | |
| GPS | `GPS_INTERVAL_MS`, `SPEED_MIN_MOVING_MS`, `SPEED_MAX_ACCURACY_M`, `GNSS_CN0_MAX` | ms; m/s; m; dB-Hz |
| Mobile signal | `CELL_INTERVAL_MS`, `CELL_GRAPH_*`, `CELL_MAX_NEIGHBOURS` | ms; dBm; rows |
| Wi-Fi signal | `WIFI_INTERVAL_MS`, `WIFI_GRAPH_*`, `WIFI_SCAN_INTERVAL_MS`, `WIFI_NEARBY_INTERVAL_MS`, `WIFI_MAX_NETWORKS` | ms; dBm; rows |
| Radars | `CELL_RADAR_STRONG_DBM`, `CELL_RADAR_WEAK_DBM`, `RADAR_MAX_ITEMS`, `RADAR_LABEL_CHARS`, `RADAR_HOLD_MS` | dBm; dots; characters; ms |
| GPS search | `GNSS_USABLE_CN0`, `GNSS_NEEDED` | dB-Hz; satellites |
| Bluetooth radar | `BLUETOOTH_INTERVAL_MS`, `BLUETOOTH_DBM_AT_1M`, `BLUETOOTH_MAX_ROWS` | ms; dBm; rows |
| Sound spectrum | `SPECTRUM_FFT_SIZE`, `SPECTRUM_BANDS`, `SPECTRUM_MIN_HZ` / `MAX_HZ`, `SPECTRUM_MIN_DB` / `MAX_DB`, `SPECTRUM_NOTE_MIN_DB`, `SPECTRUM_DECAY_DB` | samples; bars; Hz; dB |
| Pedometer | `STEP_GOAL_*`, `STRIDE_*_CM`, `STEP_PACE_WINDOW_MS`; fallback detection `STEP_SWING_UP`, `STEP_SWING_DOWN`, `STEP_MIN_INTERVAL_MS` | steps; cm; ms; m/s² |
| Internet test | `NET_TEST_BASE_URL`, `NET_PHASE_MS`, `NET_DOWNLOAD_BYTES`, `NET_UPLOAD_BYTES`, `*_METERED`, `NET_*_STREAMS`, `NET_LATENCY_SAMPLES`, `NET_TIMEOUT_MS` | server; ms; bytes; connections |
| Sensors / battery | `SENSOR_ROW_INTERVAL_MS`, `BATTERY_INTERVAL_MS`, `BATTERY_MICROAMP_THRESHOLD` | ms; raw units |
| Morse light | `MORSE_UNIT_*` (default 200), `MORSE_REPEAT_DEFAULT`, `MORSE_MAX_CHARS` | ms per dot; characters |
| Ruler | `RULER_FACTOR_*` | multiplier |
| Converter | `UNITS_DEFAULT_CATEGORY` | a category id |

Not configuration (fixed by definition, change only with tests): the Morse table in
`domain/Morse.kt`, unit conversion factors in `domain/UnitConverter.kt`, the intensity table in `domain/Measure.kt`, WGS84 constants in
`domain/Geo.kt`.

## 3. User preferences (runtime)

File: `app/src/main/java/com/vislupus/toolbox/config/Prefs.kt`. Precedence: stored value if
valid -> `AppConfig` default. Invalid, out-of-range or missing values fall back silently.

| Preference | Where the user changes it | Applies |
|---|---|---|
| Theme (system / light / dark) | Settings | Immediately (screen is recreated) |
| Language (system / English / Български) | Settings; on Android 13+ also the system per-app language screen | Immediately |
| Accent colour | Settings | Immediately |
| Text size (x0.85 / 1 / 1.15 / 1.3, on top of the system font size) | Settings | Immediately |
| Speed unit (km/h, mph, kn, m/s) | Settings or tap the unit in the speedometer | Immediately |
| Keep screen on in tools | Settings | Next time a tool opens |
| Level zero offsets | Level: Set zero / Clear zero | Immediately |
| Light, sound and ruler calibration | The +/- control in each tool | Immediately |
| Metal alert level and beep | Metal detector | Immediately |
| True north | Compass switch | Immediately |
| Step goal, stride length, step reset point | Pedometer | Immediately |
| Morse dot length and repeat | Morse light | Immediately |
| Last converter category | Unit converter | Remembered |

Settings > "Reset to defaults" clears every preference above.

## 4. Appearance (rebuild)

| What | File |
|---|---|
| Semantic colours, accents, satellite colours, converter category colours (light) | `app/src/main/res/values/colors.xml` |
| The same for dark mode | `app/src/main/res/values-night/colors.xml` |
| Spacing, corner radius, strokes, touch size, text sizes, gauge / graph / satellite-strip heights, tiles per row | `app/src/main/res/values/dimens.xml` |
| Base themes and accent overlays | `app/src/main/res/values/styles.xml`, `values-night/styles.xml` |
| Launcher icon | `res/mipmap-anydpi/ic_launcher.xml`, `res/drawable/ic_launcher_foreground.xml`, `launcher_background` colour |
| Tool icons (Lucide) | `app/src/main/res/drawable/ic_*.xml`; regenerate with `tools/svg2vd.py` |
| Tile order, titles and icons | `app/src/main/java/com/vislupus/toolbox/ui/Tools.kt` |

Sizes use `dp` / `sp`, never physical pixels. Keep `touch_min` at 48dp or more.

## 5. Texts and languages (rebuild)

| What | File |
|---|---|
| English (default) | `app/src/main/res/values/strings.xml` |
| Bulgarian | `app/src/main/res/values-bg/strings.xml` |
| Symbols that are not translated (dB, lx, µT, ...) | `app/src/main/res/values/symbols.xml` |
| Languages offered to the system (Android 13+) | `app/src/main/res/xml/locales_config.xml` |

To add a language: add `values-xx/strings.xml`, add the tag to `AppConfig.LANGUAGES`, to
`locales_config.xml` and to the label list in `ui/SettingsScreen.kt`.
To add an accent: add the colour to both `colors.xml`, an `Accent_Name` style, the key to
`AppConfig.ACCENTS`, the label to `accent_names` in both languages and the mapping in
`MainActivity.accentStyle`.

## 6. Secrets

Nothing secret is stored in the tracked files. The git-ignored `signing` folder holds the
release key (`release.jks`), its generated password (`keystore.properties`) and the public
certificate fingerprint (`release-cert-sha256.txt`). Keep a private backup of that folder.
`build-local.bat` (optional, git-ignored) holds machine paths only.
