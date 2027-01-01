from __future__ import annotations

import json
import pathlib


_NAMESPACE = 'anachronism'

_DYES = (
    'white', 'orange', 'magenta', 'light_blue',
    'yellow', 'lime', 'pink', 'gray',
    'light_gray', 'cyan', 'purple', 'blue',
    'brown', 'green', 'red', 'black',
)

# A leading # denotes an item tag, not an item registry ID.
_SPEAR_MATERIALS = {
    'wooden': '#minecraft:planks',
    'stone': '#minecraft:stone_tool_materials',
    'copper': 'minecraft:copper_ingot',
    'iron': 'minecraft:iron_ingot',
    'golden': 'minecraft:gold_ingot',
    'diamond': 'minecraft:diamond',
    'netherite': 'minecraft:netherite_ingot',
}


def _mod_id(name: str) -> str:
    return f'{_NAMESPACE}:{name}'


def _ingredient(value: str) -> dict[str, str]:
    if value.startswith('#'):
        return {'tag': value[1:]}
    return {'item': value}


def _write(root: pathlib.Path, directory: str, name: str, document: dict) -> None:
    destination = root / 'data' / _NAMESPACE / directory / f'{name}.json'
    destination.parent.mkdir(parents=True, exist_ok=True)
    content = json.dumps(document, ensure_ascii=False, indent=2, allow_nan=False)
    destination.write_text(content + '\n', encoding='utf-8', newline='\n')


def _item_tag(root: pathlib.Path, name: str, values: list[str]) -> None:
    _write(root, 'tags/items', name, {
        'replace': False,
        'values': values,
    })


def _shaped(
    root: pathlib.Path,
    name: str,
    pattern: list[str],
    ingredients: dict[str, str],
    category: str = 'equipment',
) -> None:
    _write(root, 'recipes', name, {
        'type': 'minecraft:crafting_shaped',
        'category': category,
        'pattern': pattern,
        'key': {
            symbol: _ingredient(value)
            for symbol, value in ingredients.items()
        },
        'result': {
            'item': _mod_id(name),
            'count': 1,
        },
    })


def _netherite_upgrade(root: pathlib.Path, name: str, base: str) -> None:
    _write(root, 'recipes', f'{name}_smithing', {
        'type': 'minecraft:smithing_transform',
        'template': {
            'item': 'minecraft:netherite_upgrade_smithing_template',
        },
        'base': {'item': base},
        'addition': {'item': 'minecraft:netherite_ingot'},
        'result': {'item': _mod_id(name)},
    })


def _generate_tags(root: pathlib.Path) -> None:
    _item_tag(root, 'bundles', [
        _mod_id('bundle'),
        *(_mod_id(f'{dye}_bundle') for dye in _DYES),
    ])

    _item_tag(root, 'spears', [
        _mod_id(f'{material}_spear')
        for material in _SPEAR_MATERIALS
    ])

    for material, ingredient in _SPEAR_MATERIALS.items():
        _item_tag(
            root,
            f'repair_materials/{material}_spear',
            [ingredient],
        )

    _item_tag(root, 'repair_materials/mace', [
        _mod_id('breeze_rod'),
    ])
    _item_tag(root, 'repair_materials/netherite_horse_armor', [
        'minecraft:netherite_ingot',
    ])


def _generate_bundle(root: pathlib.Path) -> None:
    _shaped(
        root,
        'bundle',
        ['S', 'L'],
        {
            'S': 'minecraft:string',
            'L': 'minecraft:leather',
        },
        category='misc',
    )


def _generate_spears(root: pathlib.Path) -> None:
    for material, ingredient in _SPEAR_MATERIALS.items():
        if material == 'netherite':
            continue

        _shaped(
            root,
            f'{material}_spear',
            [
                '  M',
                ' S ',
                'S  ',
            ],
            {
                'M': ingredient,
                'S': 'minecraft:stick',
            },
        )

    _netherite_upgrade(
        root,
        'netherite_spear',
        _mod_id('diamond_spear'),
    )


def _generate_wind_equipment(root: pathlib.Path) -> None:
    _shaped(
        root,
        'mace',
        ['H', 'R'],
        {
            'H': _mod_id('heavy_core'),
            'R': _mod_id('breeze_rod'),
        },
    )

    _write(root, 'recipes', 'wind_charge', {
        'type': 'minecraft:crafting_shapeless',
        'category': 'misc',
        'ingredients': [
            {'item': _mod_id('breeze_rod')},
        ],
        'result': {
            'item': _mod_id('wind_charge'),
            'count': 4,
        },
    })


def generate(root: pathlib.Path) -> None:
    """Generate Anachronism gear recipes and item tags for Forge 1.20.1."""
    _generate_tags(root)
    _generate_bundle(root)
    _generate_spears(root)
    _generate_wind_equipment(root)
    _netherite_upgrade(
        root,
        'netherite_horse_armor',
        'minecraft:diamond_horse_armor',
    )
