"""Builds app/src/main/assets/food/foods.json from dishes*.txt, foods*.txt and ideas.txt.

Nutrition comes only from USDA FoodData Central, SR Legacy (April 2018), which is public
domain (CC0). Dishes are Tapas's own typical home recipes: raw ingredient weights divided by
the cooked weight of the batch. They estimate ordinary home cooking; they aren't lab values.

Usage: python build_foods.py <folder with the SR Legacy CSV files> [--show]
Source: https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
"""
import csv
import glob
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
DEST = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "food", "foods.json")

# Ingredients by diet: V vegan, D dairy (vegetarian), E egg, M meat or fish.
# Closest USDA match where there's no exact one: paneer = queso blanco, jaggery = brown sugar,
# soya chunks = defatted soy flour, khoya = dry whole milk, makhana = dried lotus seeds, ragi = sorghum,
# singhara flour = arrowroot, tindora and parwal = zucchini, guar = cowpea pods, hilsa = herring,
# pomfret = butterfish, raw jackfruit = breadfruit, methi leaves = spinach, bamboo shoot = kohlrabi.
INGREDIENTS = {
    "V": """atta 168944, maida 169761, suji 168933, besan 174288, toor 172436, moong 174256, urad 174259,
            masoor 174284, rajma 173744, chana 173756, lobia 173758, moth 172425, ricer 169756, oats 172989,
            bajra 169702, jowar 168943, makki 170290, sabudana 169717, vermicelli 168927, pav 172796,
            bread 172818, bbread 172688, oil 171410, onion 170000, tomato 170457, potato 170026, cauli 169986,
            cabbage 169975, carrot 170393, peas 170419, spinach 168462, bhindi 169260, baingan 169228,
            capsicum 170427, beans 169961, cucumber 168409, karela 168393, lauki 169232, tori 168414,
            pumpkin 168448, mushroom 169251, coriander 169997, chilli 170497, coconut 170169,
            coconutmilk 170172, peanut 172430, almond 170567, cashew 170162, raisin 168164, sesame 170150,
            sugar 169655, jaggery 168833, soya 174275, tofu 172475, lemon 167747, tamarind 167763, mint 173475,
            drumstick 170483, corn 169998, sarson 169256, cornstarch 169698, soysauce 174277, cocoa 169593,
            sprouts 169957, bulgur 170688, papad 168106, dates 168191, banana 173944, mango 169910,
            makhana 170149, lettuce 169248, radish 168451, garlic 169230, riceflour 169714, ragi 168943,
            buckwheat 170687, singhara 170684, amaranth 170682, chanadal 173756, pomegranate 169134,
            tarol 168487, yam 170071, taro 169308, plantain 168215, ripeplantain 169130, tindora 169291,
            parwal 169291, guar 168405, sem 169234, chaulai 168385, bathua 169244, kale 168421,
            lotusroot 169250, kathal 171714, soybean 174270, brownlentil 172420, puffedrice 173912,
            cranberry 171723, ashgourd 170069, moringa 168416, cassava 169985, coconutoil 171412,
            beet 169145, ricenoodles 169742, mustardseed 170929, poppy 171330, papayagreen 169926,
            bamboo 168424, greenmango 169910, apricot 173941, pineapple 169124, ketchup 168556,
            ramen 171177, broccoli 170379, apple 171688, orange 169097, papaya 169926, grapes 174683,
            strawberry 167762, watermelon 167765, chikoo 167759, quinoa 168874, chia 170554, walnut 170187,
            cornflake 174648, cherry 171719, wildrice 169726""",
    "D": """ghee 173412, butter 173410, milk 172217, tmilk 172205, curd 171284, paneer 172224, cream 170859,
            cheese 173414, khoya 173454, condensed 171275, greek 171304, mozz 170845, icecream 167575,
            whey 173180, malt 173220, honey 169640, creamcheese 173418, darkchoc 170272, cookie 172718""",
    "E": "egg 171287, eggwhite 172183, yolk 172184, mayo 171009",
    "M": """chicken 171077, thigh 173627, wing 172390, mutton 175303, lambmince 174370, lambliver 172531, brain 172525,
            liver 171060, beef 173126, buff 175299, porkshoulder 167845, porkbelly 167812, duck 172410, fish 171952,
            fishlean 174186, kingfish 175122, pomfret 171951, mackerel 173673, hilsa 175116, sardine 173673,
            anchovy 174182, tuna 175158, prawn 175179, crab 174204, squid 174223""",
}
NUTRIENTS = {"1008": 0, "1003": 1, "1005": 2, "1004": 3, "1079": 4}  # kcal, protein, carbs, fat, fibre
DIETS = "VDEM"


def rows(pattern):
    """Every data line in the files matching [pattern], in file name order."""
    out = []
    for path in sorted(glob.glob(os.path.join(HERE, pattern))):
        with open(path, encoding="utf-8") as f:
            out += [line.rstrip("\n").split("|") for line in f if line.strip() and not line.startswith("#")]
    return out


def portions(text):
    return [[name, float(grams)] for name, grams in (p.split(":") for p in text.split(","))]


def load(folder):
    table = {}
    with open(os.path.join(folder, "food_nutrient.csv"), encoding="utf-8") as f:
        for r in csv.DictReader(f):
            if r["nutrient_id"] in NUTRIENTS:
                table.setdefault(int(r["fdc_id"]), [0.0] * 5)[NUTRIENTS[r["nutrient_id"]]] = float(r["amount"])
    return table


def build(folder):
    table = load(folder)
    ing = {}
    for diet, text in INGREDIENTS.items():
        for part in text.split(","):
            key, fdc = part.split()
            ing[key] = (table[int(fdc)], diet)
    foods, names = {}, set()

    def add(key, name, diet, group, per100, ports, also):
        assert key not in foods, f"duplicate key {key}"
        assert name not in names, f"duplicate name {name}"
        names.add(name)
        macros = per100[1] * 4 + per100[2] * 4 + per100[3] * 9
        if per100[0] > 60 and group not in ("drink", "fruit", "vegetable", "nuts") and abs(macros - per100[0]) / per100[0] > 0.15:
            print("check energy:", key, round(per100[0]), "kcal, macros give", round(macros))
        foods[key] = {"key": key, "name": name, "diet": diet, "group": group,
                      "per100": [round(v, 1) for v in per100], "portions": ports, "also": also}

    for key, name, group, cooked, ports, also, parts in rows("dishes*.txt"):
        total, diet = [0.0] * 5, "V"
        for part in parts.split(","):
            item, grams = part.split()
            values, d = ing[item]
            total = [t + v * float(grams) / 100 for t, v in zip(total, values)]
            diet = max(diet, d, key=DIETS.index)
        add(key, name, diet, group, [v * 100 / float(cooked) for v in total], portions(ports), also)
    for key, name, diet, group, fdc, ports, also in rows("foods*.txt"):
        add(key, name, diet, group, table[int(fdc)], portions(ports), also)

    ideas = []
    for name, meals, items in rows("ideas.txt"):
        out = []
        for it in items.split(";"):
            key, portion, qty = it.strip().split("/")
            assert portion in dict(map(tuple, foods[key]["portions"])), (name, key, portion)
            out.append({"key": key, "portion": portion, "quantity": float(qty)})
        ideas.append({"name": name, "meals": meals, "items": out})
    return foods, ideas


def main():
    foods, ideas = build(sys.argv[1])
    os.makedirs(os.path.dirname(DEST), exist_ok=True)
    with open(DEST, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"foods": list(foods.values()), "ideas": ideas}, f, ensure_ascii=False, separators=(",", ":"))
    print(len(foods), "foods,", len(ideas), "ideas,", os.path.getsize(DEST), "bytes")
    if "--show" in sys.argv:
        for f in foods.values():
            name, grams = f["portions"][0]
            print(f["key"], f["diet"], name, f"{grams:g}g", *[round(v * grams / 100, 1) for v in f["per100"]])
        for i in ideas:
            total = [0.0] * 5
            for it in i["items"]:
                f = foods[it["key"]]
                grams = dict(map(tuple, f["portions"]))[it["portion"]] * it["quantity"]
                total = [t + v * grams / 100 for t, v in zip(total, f["per100"])]
            print("IDEA", i["name"], i["meals"], *[round(v) for v in total])


if __name__ == "__main__":
    main()
