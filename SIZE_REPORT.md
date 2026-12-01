# Size report

## Measured release sizes

`build-release.bat` prints the exact bytes, MiB and SHA-256 of the APK at the end of every
build. Sizes of 1.0.0 to 1.3.0 were not written down; 1.3.1 was measured from the published
release file.

| Version | Date | Build | ABI | Bytes | MiB | Delta | Notes |
|---|---|---|---|---|---|---|---|
| 1.0.0 (1) | 2026-11-30 | release, R8 full mode, resource shrinking | universal (no native code) | not recorded | – | baseline | 15 tools |
| 1.1.0 (2) | 2026-11-30 | same | same | not recorded | – | vs 1.0.0 | 18 tools, gauges, radars, 13 more icons, HTTP speed test |
| 1.2.0 (3) | 2026-11-30 | same | same | not recorded | – | vs 1.1.0 | redrawn graph, compass, radar and converter; no new assets |
| 1.3.0 (4) | 2026-12-01 | same | same | not recorded | – | vs 1.2.0 | 21 tools: FFT spectrum, Bluetooth, NFC, pedometer; 3 more icons |
| 1.3.1 (5) | 2026-12-01 | same | same | 189,330 | 0.181 | – | first public release; fixes only, no new assets |

Set the size budget for later versions from this baseline, then investigate any meaningful
regression with Android Studio > Build > Analyze APK (DEX, resources, `resources.arsc`).

## What the design does to stay small (facts about the source, not a size claim)

| Area | Decision |
|---|---|
| Runtime dependencies | Kotlin standard library only. No AndroidX, AppCompat, Material Components, Compose, coroutines, Room or Play services |
| UI | Framework Views built in code and custom `Canvas` drawing; no XML layouts, no chart library |
| Native code | None, so one ABI-neutral APK and no per-ABI splits |
| Images | 34 vector drawables converted from Lucide; no PNG / WebP; adaptive launcher icon is vector only (minSdk 26) |
| Fonts | System font only |
| Languages | English and Bulgarian only; no dependency ships extra locales |
| Shrinking | R8 full mode with `proguard-android-optimize.txt`, resource shrinking, no keep rules (no reflection, JNI or serialization) |
| Metadata | `dependenciesInfo` block, Kotlin module metadata and `BuildConfig` are not packaged |
| Storage | `SharedPreferences` only; no SQLite schema because the app keeps no records |

For orientation: the app's own code is about 8,900 lines of Kotlin in 44 files and compiles to
roughly 0.8 MB of JVM class files. After R8 the 1.3.1 APK holds a 205 KB `classes.dex` and a
59 KB `resources.arsc` (uncompressed), 189,330 bytes in total as a compressed, signed APK.

## Dependencies added

| Dependency | Scope | Reason |
|---|---|---|
| `org.jetbrains.kotlin:kotlin-stdlib` (via the Kotlin plugin) | runtime | Language runtime; R8 keeps only what is used |
| `junit:junit:4.13.2` | test only | JVM unit tests; never packaged |
