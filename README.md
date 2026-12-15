# Tapas

*Tapas (तपस्)*: Sanskrit for disciplined effort. A fully offline daily-practice tracker for Android:
habits, counts and time, with strict streaks, planned rest days, bead heatmaps and weekly or monthly reviews.

- No account, backend or analytics. The build **fails** if anything requests `INTERNET`.
- Data lives in Room on the device. Backups are a JSON file you save and restore yourself.
- Product spec: [`SPEC.md`](SPEC.md). Design system ("Mala"): [`DESIGN.md`](DESIGN.md).

## Build and run

Requirements: JDK 17 or newer, and Android SDK platform 37 (the Android CLI can install it:
`android sdk install platforms/android-37.0 build-tools/37.0.0`).

```sh
./gradlew :app:installDebug          # debug build on a connected phone or emulator
./gradlew :app:testDebugUnitTest     # 144 JVM tests (domain, Room via Robolectric, contrast audit)
./gradlew :app:assembleRelease       # R8-shrunk release APK (about 4 MB)
```

The release build is signed with the **debug key** so it installs locally. Configure your own
`signingConfigs` before distributing it.

## Debug-only helpers

These exist only in debug builds; they are absent from release builds.

```sh
adb shell am start -n app.tapas/.debug.SeedActivity        # replace data with 4 habits and 120 days of history
adb shell am start -n app.tapas/.debug.TriggerActivity --es what summary            # fire the evening summary now
adb shell am start -n app.tapas/.debug.TriggerActivity --es what reminder --el id 1 # fire reminder 1 now
```

## Structure

```
app/src/main/kotlin/app/tapas/
  core/time/    TimeSource (injectable clock) and DayTicker (date rollover)
  domain/       pure Kotlin: rules, streaks, heatmaps, stats, reviews, reminder and timer rules
  data/         Room entities and DAOs, repositories, DataStore settings, timer store, backup
  platform/     notifications, alarms, timer controller, broadcast receivers
  ui/           Compose screens (today, history, insights, detail, editor, settings, welcome)
  ui/components/ the Mala design system: beads, heatmap, mala strand, charts, controls
```

## Credits
- Fonts: Gotu and Hanken Grotesk, SIL Open Font License.
- Muscle map (Abilities, Body): paths from [react-native-body-highlighter](https://github.com/HichamELBSI/react-native-body-highlighter) by ELABBASSI Hicham, MIT licence. The licence ships in `app/src/main/assets/maps`.
- Brain (Abilities, Mind): "Brain diagram without text" after Gray's Anatomy, public domain, from Wikimedia Commons.
- The exercise library and the Train features are written for Tapas. Ideas came from openGym, but none of its code or media is used.
- Food values: worked out from [USDA FoodData Central, SR Legacy](https://fdc.nal.usda.gov/download-datasets), public domain (CC0). To rebuild `foods.json`, unzip the SR Legacy CSV download and run `python tools/food/build_foods.py <csv folder>`.
