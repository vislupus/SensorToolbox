# Changelog

All notable changes, newest first.

SensorToolbox was written for its owner, Nikola Bozhinov, with Claude (Anthropic) as the
coding assistant. The assistant worked in a sandbox without the Android SDK, called "the
authoring machine" below: there it could type-check the Kotlin code against the Android API,
run the JVM unit tests and check resources, but not run Gradle, R8 or a device. Every version
was then built on the owner's Windows PC and tried on his phone; the "Verification" tables
record which checks ran where, and the "Fixed" sections record what that testing found.

The public repository starts at 1.3.1; the source of earlier versions was not kept.

## Repository - 2026-12-01

- Published on GitHub as `vislupus/SensorToolbox`, MIT licence. First release: 1.3.1.
- The release build now writes `dist\SensorToolbox.apk` plus a versioned copy such as
  `dist\SensorToolbox-1.3.1.apk` (previously `dist\app-release.apk`); `install-release.bat`
  installs `dist\SensorToolbox.apk`. The Gradle root project is named `SensorToolbox`. The
  application ID stays `com.vislupus.toolbox`, so installed copies keep updating.
- `.gitattributes` keeps CRLF line endings for the Windows scripts on every platform.

## 1.3.1 (versionCode 5) - 2026-12-01 (built and run by the owner; first public release)

### Fixed
- Graphs: a new, higher peak could show its marker for a moment and then lose it. Each point
  of the line covers a quarter of a second, and a later, lower reading in the same quarter
  second overwrote the peak. Every point now keeps both its lowest and highest reading and the
  line is drawn through both, so a recorded peak stays.
- Graphs: the peak number is always above its point. Room for it is kept free above the top of
  the scale instead of moving the number below the point.
- Pedometer: showed nothing when the phone's step counter did not report. Steps are now
  counted from the accelerometer straight away (while the screen is open) and the tool
  switches to the hardware counter when that reports. The permission prompt no longer hides
  the screen, and a line under the gauge says which source is in use.
- Battery: "Time to full" was empty on phones that do not provide it. It is now estimated
  from the charge counter and charging current, or from how fast the level rises, and marked
  with "≈".

### Changed
- GPS: the status is a card with a coloured dot, a title, a seconds counter (or the fix time)
  and the progress bar. The sky plot and signal bars moved to the top, above the satellite
  tiles and the coordinates. While searching, a beam sweeps around the sky plot.

### Verification of 1.3.1

| Check | Result | Evidence |
|---|---|---|
| Kotlin sources type-check against the Android 35 API | PASS | `kotlinc` 2.1.20, JVM target 17, 44 files, 0 errors |
| JVM unit tests | PASS | 68 tests, now including the accelerometer step detector (walking, stillness, shaking) and the charge-time estimates |
| Resource consistency | PASS | Script check: references resolve, EN/BG parity, no unused resources |
| Gradle build, lint, R8, signed APK | NOT RUN for 1.3.1 | No Android SDK on the authoring machine; 1.3.0 was built and run by the owner |
| Graph, pedometer, battery and GPS changes on a device | NOT RUN | No device. Why the hardware step counter stayed silent on the owner's phone is not known; the fallback works around it |

## 1.3.0 (versionCode 4) - 2026-11-30 (built and run by the owner)

### Added
- Sound spectrum: FFT bars from 40 Hz to 16 kHz, strongest frequency and nearest note.
- Bluetooth radar: Bluetooth LE devices advertising nearby, with a rough distance.
- NFC reader: tag identifier, technologies, type and NDEF content. Read-only.
- Pedometer: steps since the last reset from the hardware step counter, distance, pace, goal.
- GPS: search indication (seconds elapsed, satellites with a usable signal out of the four
  needed, progress bar) and the last known position, marked as old, while waiting for a fix.
- Graphs: the highest value on screen is marked with a dot and its number.

### Changed
- GPS position and Satellites are one tool, "GPS": status, satellite tiles, coordinates and
  details on the first screen, sky plot and signal bars below.
- Satellite tiles are in two rows and always present (greyed out while nothing is in view).
- Graphs: the 60 s mark is shown at the right edge.
- Mobile and Wi-Fi radar: slightly smaller so nothing is cut off; a transmitter now stays on the
  radar for 15 seconds after it was last reported, and an empty answer from the modem or the
  Wi-Fi scanner no longer blanks the picture.
- Unit converter: large numbers are grouped in threes (1 000 000); the comparison bars are
  gone; every category has its own colour, used by the pickers, the input line and the results.
  Copying a result copies the plain number without the grouping spaces.
- New permissions: `NFC`, `BLUETOOTH`, `BLUETOOTH_ADMIN` (normal); `BLUETOOTH_SCAN` and
  `ACTIVITY_RECOGNITION` (asked when the Bluetooth radar or the pedometer is opened).

### Fixed on 2026-12-01
- Unpacking 1.3.0 over an older folder left the removed `SatellitesScreen.kt` behind, which
  failed to compile. The scripts now delete the files listed in `tools\obsolete.txt` before
  building.

### Verification of 1.3.0

| Check | Result | Evidence |
|---|---|---|
| Kotlin sources type-check against the Android 35 API | PASS | `kotlinc` 2.1.20, JVM target 17, 44 files, 0 errors |
| JVM unit tests | PASS | 66 tests, now including the FFT, band levels, note names, NFC text decoding, number grouping, Bluetooth distance and step maths |
| Resource consistency | PASS | Script check: references resolve, EN/BG parity, no unused resources |
| Gradle build, lint, R8, signed APK | NOT RUN for 1.3.0 | No Android SDK on the authoring machine; 1.2.0 was built and run by the owner |
| NFC, Bluetooth, microphone spectrum and step sensor on a device | NOT RUN | No device: these screens have never been executed |

## 1.2.0 (versionCode 3) - 2026-11-30 (built and run by the owner)

### Changed
- Graphs start at the left and grow to the right; the time axis counts seconds from the start
  (no negative numbers) and scrolls once 60 seconds are shown. Graphs now refresh by themselves
  four times a second instead of only when a sensor reports, so they no longer appear frozen.
- Compass: numbered dial, large cardinal and small intercardinal letters, a two-tone needle
  with the red half to north, bezel, pivot and index mark.
- Ruler: the length from zero to the marker is shaded with a very faint band.
- Light meter: the unit table gives the labels more width, so "ISO 100" stays on one line.
- GPS position and Satellites: large tiles show satellites used / in view in total and per
  constellation (GPS, GLONASS, Galileo, BeiDou, QZSS), each under a bar in its colour.
- Mobile and Wi-Fi radar: as wide as the screen and square; captions are placed so that they do
  not overlap (a dot loses its caption only when no free spot exists).
- Unit converter: the category is a drop-down list with icons; the value and its unit are on
  one line, with the unit taking the width it needs and the value the rest; results use the same
  one-line layout with the unit in a pill and a comparison bar underneath.

### Verification of 1.2.0

| Check | Result | Evidence |
|---|---|---|
| Kotlin sources type-check against the Android 35 API | PASS | `kotlinc` 2.1.20, JVM target 17, 39 files, 0 errors |
| JVM unit tests | PASS | 54 tests (domain logic unchanged in this version) |
| Resource consistency | PASS | Script check: references resolve, EN/BG parity, no unused resources |
| Gradle build, lint, R8, signed APK | NOT RUN for 1.2.0 | No Android SDK on the authoring machine; 1.1.0 was built and run by the owner |
| Look and behaviour of the redrawn views on a device | NOT RUN | No device: layout, text fit and animation were not seen |

## 1.1.0 (versionCode 2) - 2026-11-30 (built and run by the owner)

### Added
- Internet test: ping, jitter, download and upload speed against a configurable HTTPS server,
  connection type including 2G-5G where Android reveals it, Android's own bandwidth estimate.
- Sensors: every standard sensor of the phone with live raw readings.
- Battery: level, temperature, voltage, current, power, status, health, time to full.
- Mobile signal: signal radar and the distance to the tower when a timing advance is reported.
- Wi-Fi signal: estimated distance and a distance radar of nearby networks.
- Metal detector: X / Y / Z components of the magnetic field.
- GPS position: compass heading (true north once a position is known) and tilt.

### Changed
- Graphs now cover the last 60 seconds in real time, with a labelled value axis and time axis.
- Meters show the reading on an arc gauge.
- GPS position fits on one screen.
- Unit converter redesigned: icon chips for categories, chips for the source unit, a grid of
  results with animated comparison bars.
- Home tiles have soft icon badges.
- New normal permissions (no prompt): `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_BASIC_PHONE_STATE`.
  The app is no longer strictly offline: the internet test uses the network after Start is pressed.

### Verification of 1.1.0

| Check | Result | Evidence |
|---|---|---|
| Kotlin sources type-check against the Android 35 API | PASS | `kotlinc` 2.1.20, JVM target 17, 38 files, 0 errors |
| JVM unit tests | PASS | 54 tests, including the speed-test engine run against a local HTTP server (normal run, time limit, server error, unreachable server, cancel) |
| Resource consistency | PASS | Script check: references resolve, EN/BG parity, no unused resources |
| Gradle build, lint, R8, signed APK | NOT RUN for 1.1.0 | No Android SDK on the authoring machine; 1.0.0 was built and signed by the owner |
| Internet test against the real server | NOT RUN | The authoring machine cannot reach it; only the local test server was used |
| Device behaviour of the new screens, gauges, radars and animations | NOT RUN | No device |

## 1.0.0 (versionCode 1) - 2026-11-29 - initial version (built, signed and run by the owner on 2026-11-30)

### Changed on 2026-11-30: one-click build
- `build-release.bat` needs no setup: Gradle creates the release key, its password and the
  certificate fingerprint in the project's `signing` folder on the first release build.
- Removed `setup-signing.bat`, `keystore.properties.example` and the manual
  `EXPECTED_CERT_SHA256` step. `build-local.bat` is now optional and holds paths only.
- Fixed: a Windows path with backslashes in the old `keystore.properties` was corrupted
  (`\n` was read as a line break), which made `validateSigningRelease` fail.

### Added on 2026-11-30 (same version, nothing has been distributed yet)
- Mobile signal tool: strength, level and operator; with location permission the connected
  cells (LTE, 5G NR, UMTS, GSM, CDMA; dual SIM) with identifiers and radio measurements, and
  neighbouring cells.
- Wi-Fi signal tool: RSSI, quality, channel, band, link speed, standard, IP address; with
  location permission the network name and nearby networks.
- Morse light: text to Morse code (Latin, digits, punctuation, Bulgarian Cyrillic) flashed
  with the camera LED and an on-screen lamp; dot length, repeat and a steady light.
- Light meter: foot-candles, EV at ISO 100, and daylight estimates of W/m² and PPFD.
- New normal permissions `ACCESS_WIFI_STATE` and `CHANGE_WIFI_STATE` (no prompt).

### Added
- Twelve tools: level, compass, ruler, protractor, sound meter, light meter, vibration meter,
  metal detector, GPS position, speedometer, satellites, unit converter.
- Settings: theme (system / light / dark), language (system / English / Bulgarian), accent
  colour, text size, speed unit, keep-screen-on, reset to defaults.
- English and Bulgarian texts; 24-hour time; edge-to-edge layout; predictive-back ready.
- Windows scripts: `build-release.bat`, `run-dev.bat`, `test.bat`, `install-release.bat`.

### Verification of this delivery

| Check | Result | Evidence |
|---|---|---|
| Kotlin sources type-check against the Android 35 API | PASS | `kotlinc` 2.1.20, JVM target 17, 31 files, 0 errors, 0 warnings, with a generated stand-in for `R` |
| JVM unit tests (`app/src/test`) | PASS | 38 tests run with JUnit 4.13.2: unit conversion, coordinate formats and UTM, sound maths, angles, level geometry, speed units, Morse encoding and timing, light units, Wi-Fi channel and quality maths |
| Automatic signing logic (key creation, reuse, lost-key refusal, interrupted first run) | PASS | The functions from `app/build.gradle.kts` run in a test harness on JDK 21; fingerprint matches `keytool -list` |
| Resource consistency | PASS | Script check: every `R.*` and `@type/name` reference resolves, EN/BG keys and format arguments match, no unused resources, XML well-formed |
| Gradle build (`assembleDebug`, `assembleRelease`) | NOT RUN here | Android Gradle Plugin and SDK were not reachable from the authoring machine. On the owner's PC the build reached the signing step (JDK, SDK and plugins resolved) and stopped there because of the path bug fixed above |
| `aapt2` resource compilation, manifest merge | NOT RUN | same reason |
| Android lint (`lintRelease`) | NOT RUN | same reason |
| R8 shrinking, signed release, `apksigner verify` | NOT RUN | no SDK and no release key |
| APK size | NOT MEASURED | no APK exists yet |
| Windows `.bat` scripts | NOT RUN | written for CMD, never executed |
| Device behaviour (sensors, microphone, GPS, modem, Wi-Fi, flash, permissions, themes, languages, TalkBack) | NOT RUN | no device |

A successful type-check is not evidence that the app behaves correctly at run time.
