"""Generate Anachronism wind-related loot tables for Minecraft 1.20.1."""

import json
import pathlib


def _uniform(minimum: int, maximum: int) -> dict:
    return {
        "type": "minecraft:uniform",
        "min": minimum,
        "max": maximum,
    }


def _item(name: str, weight: int = 1, minimum: int = 1, maximum: int = 1) -> dict:
    entry = {
        "type": "minecraft:item",
        "name": name,
    }
    if weight != 1:
        entry["weight"] = weight
    if minimum != 1 or maximum != 1:
        entry["functions"] = [
            {
                "function": "minecraft:set_count",
                "count": _uniform(minimum, maximum),
            }
        ]
    return entry


def _chance_pool(chance: float, entry: dict) -> dict:
    return {
        "rolls": 1,
        "conditions": [
            {
                "condition": "minecraft:random_chance",
                "chance": chance,
            }
        ],
        "entries": [entry],
    }


def _breeze_loot() -> dict:
    rod = _item("anachronism:breeze_rod", minimum=1, maximum=2)
    rod["functions"].append(
        {
            "function": "minecraft:looting_enchant",
            "count": _uniform(0, 1),
        }
    )
    return {
        "type": "minecraft:entity",
        "pools": [
            {
                "rolls": 1,
                "conditions": [
                    {"condition": "minecraft:killed_by_player"}
                ],
                "entries": [rod],
            }
        ],
    }


def _breeze_room_loot() -> dict:
    wind_burst_book = _item("minecraft:enchanted_book")
    wind_burst_book["functions"] = [
        {
            "function": "minecraft:set_nbt",
            "tag": '{StoredEnchantments:[{id:"anachronism:wind_burst",lvl:1s}]}',
        }
    ]
    return {
        "type": "minecraft:chest",
        "pools": [
            _chance_pool(0.075, _item("anachronism:heavy_core")),
            _chance_pool(0.05, wind_burst_book),
            {
                "rolls": _uniform(3, 5),
                "entries": [
                    _item("anachronism:wind_charge", 18, 2, 6),
                    _item("minecraft:copper_ingot", 16, 3, 8),
                    _item("minecraft:arrow", 14, 4, 12),
                    _item("minecraft:baked_potato", 12, 2, 5),
                    _item("minecraft:iron_ingot", 10, 1, 4),
                    _item("minecraft:feather", 8, 2, 6),
                    _item("minecraft:emerald", 7, 1, 3),
                    _item("minecraft:experience_bottle", 6, 2, 5),
                    _item("minecraft:gold_ingot", 5, 1, 3),
                    _item("minecraft:golden_apple", 3),
                    _item("minecraft:diamond", 1),
                ],
            },
        ],
    }


def generate(root: pathlib.Path) -> None:
    """Write only the two assigned server-side loot table resources."""
    base = root / "data" / "anachronism" / "loot_tables"
    tables = {
        "entities/breeze.json": _breeze_loot(),
        "chests/breeze_room.json": _breeze_room_loot(),
    }
    for relative_path, table in tables.items():
        destination = base / relative_path
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_text(
            json.dumps(table, ensure_ascii=False, indent=2, allow_nan=False) + "\n",
            encoding="utf-8",
        )
