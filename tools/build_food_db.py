#!/usr/bin/env python3
"""Regenerate app/src/main/assets/foods.tsv from USDA FoodData Central.

Source: USDA FoodData Central (https://fdc.nal.usda.gov), SR Legacy and
Foundation Foods CSV downloads. FDC data is public domain (CC0 1.0).

Usage:
    python3 tools/build_food_db.py SR_LEGACY_CSV_DIR FOUNDATION_CSV_DIR [OUT]

Download and unzip the CSV releases first, for example:
    https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
    https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_foundation_food_csv_2026-10-29.zip

Output: one food per line, tab separated, values per 100 g:
    fdc_id  name  category  kcal  protein  carbs  fat  fibre  portions
where portions is "label=grams" pairs joined by "|". The first line is a
header comment starting with "#".
"""
import csv
import os
import sys

ENERGY = ["1008", "2048", "2047"]  # kcal; Foundation foods often only have Atwater values
PROTEIN, FAT, FIBRE = "1003", "1004", "1079"
CARBS = ["1005", "1050"]
WANTED = set(ENERGY + CARBS + [PROTEIN, FAT, FIBRE])

# Categories that add bulk without being useful for everyday logging.
SKIP_CATEGORIES = {"Baby Foods", "American Indian/Alaska Native Foods"}
MAX_PORTIONS = 5


def rows(path):
    with open(path, newline="", encoding="utf-8") as f:
        yield from csv.DictReader(f)


def load(d, data_type):
    cats = {r["id"]: r["description"] for r in rows(os.path.join(d, "food_category.csv"))}
    units = {r["id"]: r["name"] for r in rows(os.path.join(d, "measure_unit.csv"))}
    foods = {}
    for r in rows(os.path.join(d, "food.csv")):
        if r["data_type"] != data_type:
            continue
        cat = cats.get(r["food_category_id"], "")
        if cat in SKIP_CATEGORIES:
            continue
        foods[r["fdc_id"]] = {"name": r["description"].strip(), "cat": cat, "n": {}, "portions": []}
    for r in rows(os.path.join(d, "food_nutrient.csv")):
        f = foods.get(r["fdc_id"])
        if f is not None and r["nutrient_id"] in WANTED and r["amount"]:
            f["n"][r["nutrient_id"]] = float(r["amount"])
    for r in rows(os.path.join(d, "food_portion.csv")):
        f = foods.get(r["fdc_id"])
        if f is None or not r["gram_weight"]:
            continue
        grams = float(r["gram_weight"])
        if grams <= 0:
            continue
        amount = r["amount"] or "1"
        try:
            amount = fmt(float(amount))
        except ValueError:
            pass
        unit = units.get(r["measure_unit_id"], "")
        if unit in ("undetermined", "unknown"):
            unit = ""
        desc = (r["portion_description"] or r["modifier"] or "").strip()
        if desc.lower() == "quantity not specified" or desc.isdigit():
            desc = ""
        label = " ".join(x for x in (amount, unit, desc) if x).replace("=", "-").replace("|", "/").replace("\t", " ")
        if label and label != amount:
            f["portions"].append((label, grams))
    return foods


def fmt(v):
    return ("%.1f" % v).rstrip("0").rstrip(".") if v else "0"


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    out = sys.argv[3] if len(sys.argv) > 3 else os.path.join(
        os.path.dirname(__file__), "..", "app", "src", "main", "assets", "foods.tsv")
    foods = {}
    foods.update(load(sys.argv[1], "sr_legacy_food"))
    foods.update(load(sys.argv[2], "foundation_food"))

    lines = []
    seen = set()
    for fid, f in sorted(foods.items(), key=lambda kv: kv[1]["name"].lower()):
        n = f["n"]
        kcal = next((n[k] for k in ENERGY if k in n), None)
        carbs = next((n[k] for k in CARBS if k in n), None)
        if kcal is None or PROTEIN not in n or FAT not in n or carbs is None:
            continue
        key = f["name"].lower()
        if key in seen:
            continue
        seen.add(key)
        portions, labels = [], set()
        for label, grams in f["portions"]:
            if label.lower() in labels:
                continue
            labels.add(label.lower())
            portions.append("%s=%s" % (label, fmt(grams)))
            if len(portions) >= MAX_PORTIONS:
                break
        lines.append("\t".join([
            fid, f["name"].replace("\t", " "), f["cat"], fmt(kcal), fmt(n[PROTEIN]),
            fmt(max(carbs, 0)), fmt(n[FAT]), fmt(n.get(FIBRE, 0)), "|".join(portions),
        ]))
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        f.write("# USDA FoodData Central (SR Legacy + Foundation Foods), public domain CC0 1.0. Per 100 g: "
                "fdc_id name category kcal protein carbs fat fibre portions\n")
        f.write("\n".join(lines) + "\n")
    print("wrote %d foods to %s (%d bytes)" % (len(lines), out, os.path.getsize(out)))


if __name__ == "__main__":
    main()
