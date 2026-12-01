# Toolbox (com.vislupus.toolbox)

Twenty-one tools in one small Android-only Kotlin app. No ads, no analytics, no accounts.
Everything works offline except the internet test, which uses the network only after you press
Start.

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
| GPS | GNSS, rotation vector | Status card with search progress, sky plot (animated while searching) and signal bars, satellites used / in view per constellation, decimal / DMM / DMS / UTM coordinates, altitude, accuracy, speed, course, compass heading, tilt, copy / share / map |
| Speedometer | GPS | Speed, max, average, trip distance, graph; manual distance-over-time timer |
| Mobile signal | modem | dBm gauge, level, operator; with location permission the connected and neighbouring cells, a signal radar and the distance to the tower when the network reports a timing advance |
| Wi-Fi signal | Wi-Fi | RSSI in dBm and %, channel, band, link speed, standard, IP, estimated distance; with location permission nearby networks on a distance radar |
| Bluetooth radar | Bluetooth LE | Devices advertising nearby with signal strength and a rough distance, on a radar and in a list |
| Internet test | network | Ping, jitter, download and upload speed, connection type (Wi-Fi / 2G-5G), Android's own bandwidth estimate |
| NFC reader | NFC | Tag identifier, technologies, type, NDEF memory and the texts, links and other records stored on the tag |
| Morse light | camera flash | Typed text (Latin, digits, punctuation, Bulgarian Cyrillic) shown as Morse code and flashed; dot length, repeat, steady light |
| Sensors | all sensors | Every standard sensor the phone has, with live raw readings |
| Battery | system | Level, temperature, voltage, current and power, charging state, health, time to full (estimated when the phone gives none) |
| Pedometer | step counter, accelerometer | Steps since the last reset from the hardware counter (counted even while the app is closed); until that reports, steps counted from the accelerometer while the screen is open; distance, steps per minute, daily goal |
| Unit converter | - | 12 categories, 95 units; category drop-down with a colour per category, value and unit on one line, large numbers grouped in threes |

Graphs start at the left and run to the right with a value axis and a time axis in seconds since
the start; after 60 seconds they scroll. The highest value on screen is marked with its number above it. Each
point of the line covers a quarter of a second and keeps both the lowest and the highest reading
of that time, so short spikes are not lost. They advance by themselves, so they keep moving even when
a sensor only reports changes. Sensor readings are
indications, not certified measurements: phone sensors and microphones are not calibrated
instruments.

## Status of this delivery

Version 1.0.0 was built, signed and run by the owner on Windows 11 and a phone. The changes in
1.1.0 to 1.3.1 (see `CHANGELOG.md`) were type-checked and unit-tested on the authoring machine but
**have not yet been built with Gradle or run on a device there**; the next build is their real test.

## Quick start

1. Install Android Studio once (it brings the JDK and the Android SDK; open it once and let the
   setup wizard finish).
2. Double-click **`build-release.bat`**.

That is all. Nothing has to be edited or configured. The first run downloads the pinned build
tools (Gradle 8.11.1, AGP 8.7.3, Kotlin 2.1.20; internet needed once), creates the release key
inside the project and produces `dist\app-release.apk`.

To put it on a phone: enable USB debugging, connect it and double-click `install-release.bat`,
or copy `dist\app-release.apk` to the phone and open it there.

## Scripts (double-click)

| Script | Purpose |
|---|---|
| `build-release.bat` | Builds, signs and verifies the release, then copies it to `dist\app-release.apk` |
| `install-release.bat` | Installs the verified `dist\app-release.apk` on the connected phone (keeps data) |
| `run-dev.bat` | Builds the debug variant, installs it on the connected phone / emulator and starts it |
| `test.bat` | Android lint (release) and JVM unit tests |

All scripts accept `/nopause`, stop at the first error and never update the SDK, accept
licences, clean caches, uninstall the app or clear its data.

If Android Studio or the SDK is installed somewhere unusual, the script says what it could
not find; only then copy `build-local.example.bat` to `build-local.bat` and set the path.

## Signing (automatic)

Everything lives in the `signing` folder inside the project:

| File | What it is |
|---|---|
| `signing\release.jks` | The release key, created by the first `build-release.bat` run |
| `signing\keystore.properties` | Its randomly generated password |
| `signing\release-cert-sha256.txt` | The certificate fingerprint every later build is checked against |

**Back up the `signing` folder privately** (USB stick, password manager, encrypted cloud).
Android only accepts updates signed with the same key, so if the folder is lost the app has to
be uninstalled and installed fresh. Do not share the folder; it is git-ignored.

Safety rules built into the build:

- a key is created only when there is none and none was ever recorded;
- if the key file disappears while its fingerprint is still recorded, the build stops instead
  of quietly making a new, incompatible key;
- there is no fallback to the debug key, and an APK signed with any other key is not copied to
  `dist`.

To use a key you already have, put it at `signing\release.jks` with alias `toolbox` and write
`password=...` into `signing\keystore.properties` before the first build.

## Building a release

Double-click `build-release.bat`. It:

1. checks JDK 21, the SDK, `apksigner` and `aapt2`;
2. deletes any stale APK and runs `gradlew.bat assembleRelease --no-configuration-cache`
   (R8 full mode, resource shrinking; creates the release key on the first run);
3. verifies the signature with `apksigner verify --verbose --print-certs` and compares the
   certificate with the fingerprint in `signing\release-cert-sha256.txt`;
4. checks the application ID and that the APK holds no native libraries (ABI-neutral);
5. only then copies it to `dist\app-release.apk` and prints version, absolute path, exact
   bytes, MiB and SHA-256.

Record the printed size in `SIZE_REPORT.md`.

## Updating the project itself

Unpack a new version of the project over the existing folder; the `signing` folder is not part
of the archive and stays as it is. Files that a newer version no longer contains are listed in
`tools\obsolete.txt` and are deleted automatically by the scripts, so leftovers from an older
version cannot break the build.

## Updating

Raise `versionCode` (and `versionName`) in `app/build.gradle.kts` for every version you
distribute, build, then run `install-release.bat` or
`adb -s <serial> install -r dist\app-release.apk`. Settings survive updates as long as the
application ID and the `signing` folder stay the same. If the install fails with a signature
mismatch or a downgrade error, stop and investigate; do not uninstall as a workaround.

## Development

- `run-dev.bat` for a quick device run; the debug build is `com.vislupus.toolbox.debug`, so it
  lives beside the release without touching its data.
- Or open the project folder in Android Studio and use Run / Debug. The UI is built in code
  with framework Views, so there are no XML layouts or Compose previews; Apply Changes works
  for method bodies, other changes need a rebuild.
- JVM tests live in `app/src/test`, pure logic in `app/src/main/java/.../domain`.

## Where things live

| What | Where |
|---|---|
| Behaviour defaults and ranges | `app/src/main/java/com/vislupus/toolbox/config/AppConfig.kt` |
| User preferences (validated) | `.../config/Prefs.kt` |
| Colours, sizes, texts | `app/src/main/res/values*/` (see `CONFIG.md`) |
| Tool catalogue and tile order | `.../ui/Tools.kt` |
| One file per tool | `.../tools/` |
| Pure, tested logic | `.../domain/` |
| Release output | `dist\app-release.apk` |
| Release key, password, fingerprint | `signing\` (back it up) |
| R8 mapping (keep privately per version) | `app\build\outputs\mapping\release\mapping.txt` |

## Data, privacy and backup

- The app stores only preferences and calibrations (`SharedPreferences`, app-private).
  There are no user records, so there is no database and no import / export.
- Microphone audio is analysed in memory and discarded; nothing is recorded.
- Location is read only while a GPS tool is open and leaves the phone only through the
  Share / Map buttons you press. The compass reads the last known location for true north.
- Cell, Wi-Fi and Bluetooth details are only displayed; they are never stored, logged or sent.
- The Bluetooth radar only listens to what devices broadcast and never connects to them.
- The NFC reader only reads: it never writes to a tag and never opens a link found on one.
- The pedometer stores one number: the step-counter value at the last reset.
- The internet test is the only feature that uses the network, and only after Start is pressed.
  It downloads and uploads meaningless test data to and from the server shown on the screen
  (`speed.cloudflare.com` by default, set in `AppConfig.NET_TEST_BASE_URL`). That server sees
  what any web request reveals (your IP address). One test moves up to about 80 MB on Wi-Fi and
  about 28 MB on a metered connection; the amount is shown before you start.
- Nothing runs in the background: every sensor, the microphone and GPS stop when the tool
  or the app leaves the screen.
- Android backup and device transfer are disabled (`allowBackup="false"` plus
  `data_extraction_rules.xml`). Uninstalling or clearing data resets the settings.

## Permissions

| Permission | Asked when | Without it |
|---|---|---|
| `RECORD_AUDIO` | Opening the sound meter and tapping Allow | Sound meter shows the explanation only |
| `ACCESS_FINE_LOCATION` (+ coarse) | Opening GPS / speed / satellites, enabling true north, or tapping Allow in the mobile / Wi-Fi signal tools | GPS tools show the explanation; the compass stays magnetic; the signal tools still show strength but no cell details, network names or nearby networks |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Never asked (normal permissions) | - |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_BASIC_PHONE_STATE` | Never asked (normal permissions) | Used by the internet test only |
| `BLUETOOTH_SCAN` ("Nearby devices", Android 12+) | Opening the Bluetooth radar and tapping Allow | The radar shows the explanation only. On Android 8-11 the location permission is used instead |
| `ACTIVITY_RECOGNITION` ("Physical activity", Android 10+) | Opening the pedometer and tapping Allow | The pedometer shows the explanation only |
| `NFC`, `BLUETOOTH`, `BLUETOOTH_ADMIN` | Never asked (normal permissions) | - |

The flash needs no permission: the torch is switched through the camera service without opening the camera.
Android itself ties cell identifiers and Wi-Fi names to the location permission, because they can reveal where you are.

## Known limitations

- Not yet built or device-tested (see above).
- The speedometer trip and the statistics of each meter live only while the tool is open.
- UTM is provided; MGRS and address lookup are not.
- The "speed" reference app tracks a target with the camera; here the equivalent is a manual
  distance-over-time timer.
- The compass assumes the phone is held roughly flat.
- Radars: captions are moved apart automatically; when there is no free spot a dot is drawn
  without its caption. A transmitter stays on the radar for 15 seconds after it was last seen. Android does not tell an app where a transmitter is. The mobile radar therefore shows
  signal strength, not position, and the Wi-Fi radar shows a distance estimated from signal
  strength as if there were no walls. Dot angles only keep the dots apart. A real distance to
  the mobile tower is shown only while the network reports a timing advance (LTE steps of 78 m).
- GPS: while searching, the last known position is shown and marked as old; it can be far from
  where you are now. "Usable signal" counts satellites received at 20 dB-Hz or more.
- Bluetooth radar: only devices that are advertising are seen; many phones and headsets stay
  silent while connected. Addresses of modern devices change regularly. Distance assumes a
  typical transmitter and open space.
- NFC reader: shows NDEF content only; it does not read the protected memory of MIFARE or
  bank cards. Which tag types are supported depends on the phone's NFC chip.
- Sound spectrum: the strongest frequency is not always the pitch you hear (a low note can be
  louder in its overtones), and phone microphones roll off at the ends of the range.
- Pedometer: the hardware step counter often reports late and in batches, and a restart of the
  phone starts it again. The accelerometer fallback counts only while the screen is open and
  can be fooled by shaking. Distance is steps times the stride length you set.
- Battery: a time to full marked with "≈" is estimated from the charging current and is usually
  a little short, because the last part of a charge is slower.
- Internet test: results depend on the test server and on phone load; several parallel
  connections are used, so mobile data plans are charged for the amount shown.
- Battery: current and its sign come from the phone's fuel gauge and differ between models.
- Mobile signal: compared with the reference app there is no map of towers, history log or
  status-bar readout. Without location permission only strength and level are shown, and on
  Android 8.x nothing at all. What each modem reports (bands, SNR, timing advance, neighbours)
  varies by phone and operator.
- Wi-Fi: Android limits scans to about four per two minutes, so the nearby list can lag.
- Morse light: phone LEDs switch slowly; below about 100 ms per dot the flashes start to merge.
  Ъ and Ь follow the Bulgarian standard (-..- and -.--); letters outside the tables are skipped
  and listed.
- Light meter: lux cannot be turned into candela, lumens, nits or colour temperature; W/m² and
  PPFD are daylight-only estimates.
- The launcher icon keeps its teal background regardless of the chosen accent.

Licences of bundled third-party assets: `THIRD_PARTY_NOTICES.md`.
