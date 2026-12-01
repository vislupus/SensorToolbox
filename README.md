# SensorToolbox

Lightweight Kotlin toolbox for Android: 21 tools in one small app – level, compass, ruler,
protractor, sound meter and spectrum, light meter, metal detector, GPS with satellite view,
speedometer, mobile / Wi-Fi / Bluetooth radar, NFC reader, pedometer, Morse flashlight, unit
converter and more. No ads, no tracking, no accounts, no third-party libraries.

- **Small:** the signed release APK is about 185 KB.
- **Private:** everything works on the phone. The internet speed test is the only feature that
  uses the network, and only after you press Start.
- **Two languages:** English and Bulgarian, chosen in Settings or by the system.
- **Android 8.0 or newer** (API 26), any CPU type.

## Download and install

1. Download `SensorToolbox-<version>.apk` from the
   [latest release](https://github.com/vislupus/SensorToolbox/releases/latest).
2. Open it on the phone. Android asks once to allow installs from your browser or file
   manager; allow it, then tap Install.
3. Later versions install over the old one and keep your settings, as long as they come from
   this repository's releases (they are all signed with the same key).

The release notes list the SHA-256 of each APK and of its signing certificate, so you can
check that the file is the one published here.

## Tools

| Tool | Uses | What it shows |
|---|---|---|
| Level | accelerometer | Surface (2-axis) and edge (1-axis) level, degrees and slope %, zero calibration |
| Compass | rotation vector / magnetometer | Numbered dial with a two-tone needle, heading, 8-wind name, magnetic or true north, field strength, low-accuracy warning |
| Ruler | screen | mm and inch scales, draggable marker with the measured length shaded, calibration factor |
| Protractor | touch, accelerometer | Touch mode (angle against a baseline) and plumb-line mode |
| Sound meter | microphone | Approximate dB on a gauge, min / Leq / max, graph, calibration offset |
| Sound spectrum | microphone | Frequency bars from 40 Hz to 16 kHz, strongest frequency and nearest musical note |
| Light meter | light sensor | Lux on a gauge, min / avg / max, graph, calibration; foot-candles, EV, daylight estimates of W/m² and PPFD |
| Vibration | linear acceleration | Peak m/s², statistics, graph, rough Mercalli class |
| Metal detector | magnetometer | Field in µT with its X / Y / Z components, graph, adjustable alert level with beep |
| GPS | GNSS, rotation vector | Search progress, sky plot (animated while searching) and signal bars, satellites used / in view per constellation, decimal / DMM / DMS / UTM coordinates, altitude, accuracy, speed, course, compass heading, tilt, copy / share / map |
| Speedometer | GPS | Speed, max, average, trip distance, graph; manual distance-over-time timer |
| Mobile signal | modem | dBm gauge, level, operator; with location permission the connected and neighbouring cells, a signal radar and the distance to the tower when the network reports a timing advance |
| Wi-Fi signal | Wi-Fi | RSSI in dBm and %, channel, band, link speed, standard, IP, estimated distance; with location permission nearby networks on a distance radar |
| Bluetooth radar | Bluetooth LE | Devices advertising nearby with signal strength and a rough distance, on a radar and in a list |
| Internet test | network | Ping, jitter, download and upload speed, connection type (Wi-Fi / 2G–5G), Android's own bandwidth estimate |
| NFC reader | NFC | Tag identifier, technologies, type, NDEF memory and the texts, links and other records stored on the tag |
| Morse light | camera flash | Typed text (Latin, digits, punctuation, Bulgarian Cyrillic) shown as Morse code and flashed; dot length, repeat, steady light |
| Sensors | all sensors | Every standard sensor the phone has, with live raw readings |
| Battery | system | Level, temperature, voltage, current and power, charging state, health, time to full (estimated when the phone gives none) |
| Pedometer | step counter, accelerometer | Steps since the last reset from the hardware counter (counted even while the app is closed); until that reports, steps counted from the accelerometer while the screen is open; distance, steps per minute, daily goal |
| Unit converter | – | 12 categories, 95 units; category drop-down with a colour per category, value and unit on one line, large numbers grouped in threes |

Graphs start at the left and run to the right, with a value axis and a time axis in seconds;
after 60 seconds they scroll. The highest value on screen is marked with its number. Each point
of the line covers a quarter of a second and keeps both the lowest and the highest reading of
that time, so short spikes are not lost.

Settings offer light / dark / system theme, six accent colours, text size, language, speed unit
and keeping the screen on while a tool is open.

Sensor readings are indications, not certified measurements: phone sensors and microphones are
not calibrated instruments.

## Privacy

- The app stores only preferences and calibrations, in its private storage. There is no
  database, no account and no analytics.
- Microphone audio is analysed in memory and discarded; nothing is recorded.
- Location is read only while a location tool is open and leaves the phone only through the
  Share / Map buttons you press.
- Cell, Wi-Fi and Bluetooth details are only displayed; they are never stored or sent. The
  Bluetooth radar only listens to broadcasts and never connects to a device.
- The NFC reader only reads: it never writes to a tag and never opens a link found on one.
- The internet test exchanges meaningless test data with `speed.cloudflare.com` (configurable in
  `AppConfig.NET_TEST_BASE_URL`). That server sees what any web request reveals, such as your IP
  address. One test moves up to about 80 MB on Wi-Fi and about 28 MB on a metered connection;
  the amount is shown before you start.
- Nothing runs in the background: sensors, microphone and GPS stop when the tool or the app
  leaves the screen.
- Android cloud backup and device transfer are switched off for this app.

## Permissions

Runtime permissions are asked only when you open the tool that needs them, and every tool
explains what it does without them.

| Permission | Asked when | Without it |
|---|---|---|
| Microphone (`RECORD_AUDIO`) | Sound meter, sound spectrum | The tool shows an explanation only |
| Location (`ACCESS_FINE_LOCATION`, coarse) | GPS, speedometer, true north in the compass; optional in the mobile / Wi-Fi tools | The compass stays magnetic; the signal tools show strength but no cell details, network names or nearby networks |
| Nearby devices (`BLUETOOTH_SCAN`, Android 12+) | Bluetooth radar | The radar shows an explanation only (Android 8–11 use the location permission instead) |
| Physical activity (`ACTIVITY_RECOGNITION`, Android 10+) | Pedometer | Steps are counted from the motion sensor while the screen is open |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_BASIC_PHONE_STATE` | Never asked (normal permissions) | Used by the internet test only |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `NFC`, `BLUETOOTH`, `BLUETOOTH_ADMIN` | Never asked (normal permissions) | – |

The flash needs no permission: the torch is switched through the camera service without
opening the camera. Android ties cell identifiers and Wi-Fi names to the location permission
because they can reveal where you are.

## Building from source (Windows)

1. Install [Android Studio](https://developer.android.com/studio) once and let its setup
   wizard install the SDK. It also provides the JDK 21 the build uses.
2. Clone this repository and double-click **`build-release.bat`**.

Nothing has to be edited. The first run downloads the pinned toolchain (Gradle 8.11.1,
Android Gradle Plugin 8.7.3, Kotlin 2.1.20), creates a release key in the `signing` folder
and writes `dist\SensorToolbox.apk` plus a versioned copy such as
`dist\SensorToolbox-1.3.1.apk`.

| Script | Purpose |
|---|---|
| `build-release.bat` | Builds, signs and verifies the release, then copies it to `dist\` |
| `install-release.bat` | Installs `dist\SensorToolbox.apk` on the connected phone as an update (keeps data) |
| `run-dev.bat` | Builds the debug variant (`com.vislupus.toolbox.debug`), installs it and starts it |
| `test.bat` | Android lint (release) and JVM unit tests |

All scripts accept `/nopause`, stop at the first error and never update the SDK, accept
licences, uninstall the app or clear its data. If Android Studio or the SDK is installed in an
unusual place, copy `build-local.example.bat` to `build-local.bat` and set the path there.

### What the release build checks

1. JDK 21, the Android SDK, `apksigner` and `aapt2` are present.
2. Any stale APK is deleted, then `gradlew.bat assembleRelease --no-configuration-cache` runs
   with R8 full mode and resource shrinking.
3. The signature is verified with `apksigner` and the certificate is compared with the
   fingerprint recorded when the key was created.
4. The application ID is checked and the APK must contain no native libraries.
5. Only then is the APK copied to `dist\`, with its path, exact size and SHA-256 printed.

### Signing

The key lives in the git-ignored `signing` folder: `release.jks`, its generated password in
`keystore.properties`, and the certificate fingerprint in `release-cert-sha256.txt`.

- **Back up that folder privately.** Android accepts updates only when they are signed with
  the same key.
- A key is created only when none exists and none was ever recorded. If the key disappears
  while its fingerprint is still recorded, the build stops instead of making a new one.
- There is no fallback to the debug key.

A build made with your own key installs fine, but it cannot update a copy installed from this
repository's releases (and the other way round); uninstall one before installing the other.

For every version you distribute, raise `versionCode` and `versionName` in
`app/build.gradle.kts`.

## Project layout

| What | Where |
|---|---|
| Behaviour defaults and ranges | `app/src/main/java/com/vislupus/toolbox/config/AppConfig.kt` |
| User preferences (validated) | `.../config/Prefs.kt` |
| Colours, sizes, texts (EN / BG) | `app/src/main/res/values*/` – see [CONFIG.md](CONFIG.md) |
| Tool catalogue and tile order | `.../ui/Tools.kt` |
| One file per tool | `.../tools/` |
| Pure, unit-tested logic | `.../domain/` and `app/src/test/` |
| Icon converter (Lucide SVG to vector drawable) | `tools/svg2vd.py` |

The UI uses plain Android framework Views drawn in code, with no AndroidX, Compose or other
libraries, which keeps the APK small. Details are in [SIZE_REPORT.md](SIZE_REPORT.md).

The application ID is `com.vislupus.toolbox` and stays that way so that updates keep working.

## Known limitations

- **Radars:** Android does not tell an app where a transmitter is. The mobile radar shows
  signal strength, not position; the Wi-Fi and Bluetooth radars show a distance estimated from
  signal strength as if there were no walls. Dot angles only keep the dots apart. A real
  distance to the mobile tower is shown only while the network reports a timing advance.
- **GPS:** while searching, the last known position is shown and marked as old.
- **Mobile signal:** without location permission only strength and level are shown, and on
  Android 8.x nothing at all. What each modem reports varies by phone and operator.
- **Wi-Fi:** Android limits scans to about four per two minutes, so the nearby list can lag.
- **Bluetooth:** only devices that are advertising are seen; many headsets and phones stay
  silent while connected.
- **NFC:** shows NDEF content only; it does not read the protected memory of MIFARE or bank
  cards.
- **Sound spectrum:** the strongest frequency is not always the pitch you hear, and phone
  microphones roll off at the ends of the range.
- **Pedometer:** the hardware step counter often reports late and in batches and restarts with
  the phone; the motion-sensor fallback counts only while the screen is open.
- **Battery:** current and its sign come from the phone's fuel gauge and differ between
  models; a time to full marked with "≈" is an estimate.
- **Light meter:** lux cannot be turned into candela, lumens or colour temperature; W/m² and
  PPFD are daylight-only estimates.
- **Morse light:** phone LEDs switch slowly; below about 100 ms per dot the flashes merge.
- The speedometer trip and the statistics of each meter last only while the tool is open.

## History

The app grew from 12 tools to 21 in five versions over three days, each one built and tried on
a phone before the next. [CHANGELOG.md](CHANGELOG.md) records every version: what was added,
what was fixed after testing, and what was and was not verified at each step.

## License

[MIT](LICENSE). The icons are from [Lucide](https://lucide.dev) (ISC License); see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
