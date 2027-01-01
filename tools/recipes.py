from __future__ import annotations

import json
import pathlib


MODID = 'anachronism'

AGES = ('', 'exposed_', 'weathered_', 'oxidized_')

COPPER_BASES = (
    'copper_grate',
    'chiseled_copper',
    'copper_door',
    'copper_trapdoor',
    'copper_chain',
    'copper_bars',
    'copper_lantern',
    'copper_bulb',
    'copper_chest',
)

WOODS = (
    'oak',
    'spruce',
    'birch',
    'jungle',
    'acacia',
    'dark_oak',
    'mangrove',
    'cherry',
    'bamboo',
    'crimson',
    'warped',
)


def _mod(name: str) -> str:
    return f'{MODID}:{name}'


def _vanilla(name: str) -> str:
    return f'minecraft:{name}'


def _finish(base: str, age: str, waxed: bool) -> str:
    return ('waxed_' if waxed else '') + age + base


def _copper_block(age: str, waxed: bool) -> str:
    base = 'copper_block' if not age else age + 'copper'
    return _vanilla(('waxed_' if waxed else '') + base)


def _ingredient(value: str) -> dict:
    if value.startswith('#'):
        return {'tag': value[1:]}
    return {'item': value}


def _result(item: str, count: int) -> dict:
    if not 1 <= count <= 64:
        raise ValueError(f'Invalid result count: {count}')
    result = {'item': item}
    if count != 1:
        result['count'] = count
    return result


def _shaped(pattern: tuple[str, ...], key: dict[str, str],
            result: str, count: int = 1, category: str = 'misc',
            group: str = '') -> dict:
    if not 1 <= len(pattern) <= 3:
        raise ValueError(f'Invalid pattern height: {pattern!r}')
    width = len(pattern[0])
    if not 1 <= width <= 3 or any(len(row) != width for row in pattern):
        raise ValueError(f'Invalid pattern width: {pattern!r}')
    symbols = set(''.join(pattern)) - {' '}
    if not symbols or symbols != set(key):
        raise ValueError(f'Pattern/key mismatch: {pattern!r}, {key!r}')
    recipe = {
        'type': 'minecraft:crafting_shaped',
        'category': category,
        'pattern': list(pattern),
        'key': {symbol: _ingredient(value) for symbol, value in key.items()},
        'result': _result(result, count),
    }
    if group:
        recipe['group'] = group
    return recipe


def _shapeless(ingredients: tuple[str, ...], result: str,
               count: int = 1, category: str = 'misc',
               group: str = '') -> dict:
    if not 1 <= len(ingredients) <= 9:
        raise ValueError(f'Invalid ingredient count: {ingredients!r}')
    recipe = {
        'type': 'minecraft:crafting_shapeless',
        'category': category,
        'ingredients': [_ingredient(value) for value in ingredients],
        'result': _result(result, count),
    }
    if group:
        recipe['group'] = group
    return recipe


def _stonecutting(ingredient: str, result: str, count: int = 1) -> dict:
    if not 1 <= count <= 64:
        raise ValueError(f'Invalid stonecutting count: {count}')
    return {
        'type': 'minecraft:stonecutting',
        'ingredient': _ingredient(ingredient),
        'result': result,
        'count': count,
    }


def _recipes() -> dict[str, dict]:
    recipes: dict[str, dict] = {}

    def add(name: str, recipe: dict) -> None:
        if name in recipes:
            raise ValueError(f'Duplicate recipe id: {MODID}:{name}')
        recipes[name] = recipe

    ingot = _vanilla('copper_ingot')
    nugget = _mod('copper_nugget')
    honeycomb = _vanilla('honeycomb')


    # Preserve the oxidation and waxing state of every copper input.
    # One full block corresponds to four cut-copper units, matching the
    # vanilla 1.20.1 stonecutter yield for cut copper.
    for age in AGES:
        for waxed in (False, True):
            block = _copper_block(age, waxed)
            cut = _vanilla(_finish('cut_copper', age, waxed))
            slab = _vanilla(_finish('cut_copper_slab', age, waxed))
            grate = _finish('copper_grate', age, waxed)
            chiseled = _finish('chiseled_copper', age, waxed)
            bulb = _finish('copper_bulb', age, waxed)

            add(grate, _shaped(
                (' C ', 'C C', ' C '),
                {'C': cut},
                _mod(grate), 4, 'building', _mod('copper_grate'),
            ))
            add(chiseled, _shaped(
                ('S', 'S'),
                {'S': slab},
                _mod(chiseled), 1, 'building', _mod('chiseled_copper'),
            ))

            for target in (grate, chiseled):
                add(f'{target}_from_copper_stonecutting', _stonecutting(
                    block, _mod(target), 4,
                ))
                add(f'{target}_from_cut_copper_stonecutting', _stonecutting(
                    cut, _mod(target), 1,
                ))

            add(bulb, _shaped(
                (' C ', 'CBC', ' R '),
                {
                    'C': block,
                    'B': _vanilla('blaze_rod'),
                    'R': _vanilla('redstone'),
                },
                _mod(bulb), 4, 'redstone', _mod('copper_bulb'),
            ))

    # Ingot-based recipes produce only fresh, unwaxed blocks. Other
    # finishes are obtained by oxidation and waxing, not by converting
    # finished decorations back into raw copper.
    add('copper_door', _shaped(
        ('CC', 'CC', 'CC'),
        {'C': ingot},
        _mod('copper_door'), 3, 'redstone',
    ))
    add('copper_trapdoor', _shaped(
        ('CC', 'CC'),
        {'C': ingot},
        _mod('copper_trapdoor'), 2, 'redstone',
    ))
    add('copper_chain', _shaped(
        ('N', 'C', 'N'),
        {'N': nugget, 'C': ingot},
        _mod('copper_chain'), 1, 'building',
    ))
    add('copper_bars', _shaped(
        ('CCC', 'CCC'),
        {'C': ingot},
        _mod('copper_bars'), 16, 'building',
    ))
    add('copper_chest', _shaped(
        ('CCC', 'CHC', 'CCC'),
        {'C': ingot, 'H': _vanilla('chest')},
        _mod('copper_chest'), 1, 'redstone',
    ))

    # The standing and wall torch share one inventory item.
    add('copper_torch', _shaped(
        ('F', 'S', 'N'),
        {
            'F': '#minecraft:coals',
            'S': _vanilla('stick'),
            'N': nugget,
        },
        _mod('copper_torch'), 4,
    ))
    add('copper_lantern', _shaped(
        ('NNN', 'NTN', 'NNN'),
        {'N': nugget, 'T': _mod('copper_torch')},
        _mod('copper_lantern'),
    ))

    # Waxing never changes the oxidation stage or the item count.
    for base in COPPER_BASES:
        for age in AGES:
            source = _finish(base, age, False)
            target = _finish(base, age, True)
            add(f'{target}_from_honeycomb', _shapeless(
                (_mod(source), honeycomb),
                _mod(target), 1, 'misc', _mod('waxing_copper'),
            ))

    # Each shelf requires a single matching stripped wood material.
    # Bamboo uses its block form, while nether woods use stems.
    for wood in WOODS:
        if wood == 'bamboo':
            material = 'stripped_bamboo_block'
        elif wood in ('crimson', 'warped'):
            material = f'stripped_{wood}_stem'
        else:
            material = f'stripped_{wood}_log'
        shelf = f'{wood}_shelf'
        add(shelf, _shaped(
            ('WWW', '   ', 'WWW'),
            {'W': _vanilla(material)},
            _mod(shelf), 6, 'building', _mod('shelves'),
        ))

    add('crafter', _shaped(
        ('III', 'ICI', 'RDR'),
        {
            'I': _vanilla('iron_ingot'),
            'C': _vanilla('crafting_table'),
            'R': _vanilla('redstone'),
            'D': _vanilla('dropper'),
        },
        _mod('crafter'), 1, 'redstone',
    ))
    add('straw_bed', _shaped(
        ('HHH', 'PPP'),
        {'H': _vanilla('hay_block'), 'P': '#minecraft:planks'},
        _mod('straw_bed'),
    ))
    add('name_tag', _shaped(
        (' S', 'PI', 'P '),
        {
            'S': _vanilla('string'),
            'P': _vanilla('paper'),
            'I': _vanilla('iron_nugget'),
        },
        _vanilla('name_tag'),
    ))

    return recipes


def generate(root: pathlib.Path) -> None:
    """Write only Anachronism recipe resources beneath the resource root."""
    recipes = _recipes()
    directory = pathlib.Path(root) / 'data' / MODID / 'recipes'
    directory.mkdir(parents=True, exist_ok=True)
    for name, recipe in sorted(recipes.items()):
        destination = directory / f'{name}.json'
        content = json.dumps(recipe, ensure_ascii=False, indent=2) + '\n'
        with destination.open('w', encoding='utf-8', newline='\n') as stream:
            stream.write(content)


if __name__ == '__main__':
    import argparse

    parser = argparse.ArgumentParser(
        description='Generate Anachronism crafting and stonecutting recipes.'
    )
    parser.add_argument(
        'root', type=pathlib.Path,
        help='Resource root, for example src/main/resources',
    )
    arguments = parser.parse_args()
    generate(arguments.root)
