# Macro Tracker

A private, offline calorie and macro tracker for Android.

- **No internet permission.** The app cannot send anything anywhere. No accounts, analytics, ads or crash reporting.
- Excluded from Google cloud backup and device transfer. Use **Settings → Export backup** for a JSON copy you control.
- Daily diary split into breakfast, lunch, dinner and snacks, with a calorie ring and protein, carbs and fat bars against your targets.
- Search about 7,500 built-in foods (USDA FoodData Central) plus your own. Log by grams or by serving size.
- Your own foods, recipes made of several ingredients, and quick add of raw calories and macros.
- Barcode scanning on the phone (CameraX and ZXing). The first scan of a product asks you to copy its label once. After that, the same barcode opens that food. Nothing is looked up online.
- Recent and favourite foods, and copy a meal or a whole day from the previous day.
- History with a daily energy chart, weekly averages and an optional body-weight log.
- kcal or kJ, and kg or lb.
- The camera permission is asked for only when you tap Scan.

Built with Kotlin and Jetpack Compose, AndroidX only (no Google Play Services, ML Kit or Firebase).
All your data is one JSON file in the app's private storage (`files/macros.json`).

## Food data

The bundled list (`app/src/main/assets/foods.tsv`) comes from
[USDA FoodData Central](https://fdc.nal.usda.gov): **SR Legacy** (April 2018) and **Foundation Foods** (October 2026).
It is trimmed to energy, protein, carbohydrate, fat and fibre per 100 g, plus up to five common serving sizes per food.

> U.S. Department of Agriculture, Agricultural Research Service. FoodData Central. fdc.nal.usda.gov.

FoodData Central data are in the public domain and published under
[CC0 1.0 Universal](https://creativecommons.org/publicdomain/zero/1.0/). USDA asks that FoodData Central is named as the source.

To rebuild the file from a newer release, download and unzip the two CSV archives from the
[download page](https://fdc.nal.usda.gov/download-datasets), then run:

```bash
python3 tools/build_food_db.py path/to/FoodData_Central_sr_legacy_food_csv_2018-04 path/to/FoodData_Central_foundation_food_csv_2026-10-29
```

## Build

```bash
JAVA_HOME=/path/to/jdk-21 ./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

The release APK is signed with the debug key so it can be sideloaded. Use your own signing key before distributing it.

## License

MIT. See [LICENSE](LICENSE). The food data is public domain (CC0 1.0). ZXing and AndroidX are Apache 2.0.
