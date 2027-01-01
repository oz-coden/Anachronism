"""Generate Anachronism item models and merged English/Japanese translations.

Required original textures (not generated):
  assets/anachronism/textures/item/<item_id>.png
One texture is required for each entry in ITEM_NAMES except breeze_spawn_egg.
This includes bundle, all 16 dyed bundles, mace, heavy_core, breeze_rod,
netherite_horse_armor, all seven spears, wind_charge and ominous_bottle.
The spawn egg uses Minecraft's built-in tintable spawn egg template.
Entity renderer textures are outside the scope of this generator.
"""

import json
import pathlib


NAMESPACE = "anachronism"

DYES = {
    "white": ("White", "白色"),
    "orange": ("Orange", "橙色"),
    "magenta": ("Magenta", "赤紫色"),
    "light_blue": ("Light Blue", "空色"),
    "yellow": ("Yellow", "黄色"),
    "lime": ("Lime", "黄緑色"),
    "pink": ("Pink", "桃色"),
    "gray": ("Gray", "灰色"),
    "light_gray": ("Light Gray", "薄灰色"),
    "cyan": ("Cyan", "青緑色"),
    "purple": ("Purple", "紫色"),
    "blue": ("Blue", "青色"),
    "brown": ("Brown", "茶色"),
    "green": ("Green", "緑色"),
    "red": ("Red", "赤色"),
    "black": ("Black", "黒色"),
}

SPEAR_MATERIALS = {
    "wooden": ("Wooden", "木"),
    "stone": ("Stone", "石"),
    "copper": ("Copper", "銅"),
    "iron": ("Iron", "鉄"),
    "golden": ("Golden", "金"),
    "diamond": ("Diamond", "ダイヤモンド"),
    "netherite": ("Netherite", "ネザライト"),
}

ITEM_NAMES = {
    "bundle": ("Bundle", "バンドル"),
    **{
        f"{dye}_bundle": (f"{english} Bundle", f"{japanese}のバンドル")
        for dye, (english, japanese) in DYES.items()
    },
    "mace": ("Mace", "メイス"),
    "heavy_core": ("Heavy Core", "ヘビーコア"),
    "breeze_rod": ("Breeze Rod", "ブリーズロッド"),
    "netherite_horse_armor": ("Netherite Horse Armor", "ネザライトの馬鎧"),
    **{
        f"{material}_spear": (f"{english} Spear", f"{japanese}の槍")
        for material, (english, japanese) in SPEAR_MATERIALS.items()
    },
    "wind_charge": ("Wind Charge", "ウィンドチャージ"),
    "breeze_spawn_egg": ("Breeze Spawn Egg", "ブリーズのスポーンエッグ"),
    "ominous_bottle": ("Ominous Bottle", "不吉な瓶"),
}

ENCHANTMENT_NAMES = {
    "density": ("Density", "重撃"),
    "breach": ("Breach", "防具貫通"),
    "wind_burst": ("Wind Burst", "ウィンドバースト"),
    "lunge": ("Lunge", "突進"),
}

ENTITY_NAMES = {
    "breeze": ("Breeze", "ブリーズ"),
    "wind_charge": ("Wind Charge", "ウィンドチャージ"),
}


def _item_model(item_id: str) -> dict[str, object]:
    """Build a Minecraft 1.20.1 item model without custom loaders."""
    if item_id == "breeze_spawn_egg":
        return {"parent": "minecraft:item/template_spawn_egg"}

    handheld = item_id == "mace" or item_id.endswith("_spear")
    parent = "minecraft:item/handheld" if handheld else "minecraft:item/generated"
    return {
        "parent": parent,
        "textures": {"layer0": f"{NAMESPACE}:item/{item_id}"},
    }


def _translations(language_index: int) -> dict[str, str]:
    """Combine all assigned translation categories into one locale map."""
    result: dict[str, str] = {}
    categories = (
        ("item", ITEM_NAMES),
        ("enchantment", ENCHANTMENT_NAMES),
        ("entity", ENTITY_NAMES),
    )
    for category, names in categories:
        for registry_id, localized in names.items():
            key = f"{category}.{NAMESPACE}.{registry_id}"
            result[key] = localized[language_index]
    return result


def _write_json(path: pathlib.Path, content: dict[str, object]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(content, ensure_ascii=False, indent=2, sort_keys=True)
    path.write_text(text + "\n", encoding="utf-8")


def generate(root: pathlib.Path) -> None:
    """Write only assigned item models and the two complete locale files."""
    assets = root / "assets" / NAMESPACE
    models = assets / "models" / "item"
    languages = assets / "lang"

    for item_id in sorted(ITEM_NAMES):
        _write_json(models / f"{item_id}.json", _item_model(item_id))

    for index, locale in enumerate(("en_us", "ja_jp")):
        path = languages / f"{locale}.json"
        entries = json.loads(path.read_text(encoding="utf8")) if path.exists() else {}
        entries.update(_translations(index))
        hints = {"capacity": ("Capacity %s / %s", "容量 %s / %s"), "empty": ("Empty","空"), "selection": ("Selected %s / %s","選択中 %s / %s"), "omitted": ("  ... (%s more)","  … 他%s件"), "scroll_hint": ("Scroll to select","スクロールで選択")}
        entries.update({"tooltip.anachronism.bundle."+k:v[index] for k,v in hints.items()})
        _write_json(path, entries)
