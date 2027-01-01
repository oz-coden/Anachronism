from __future__ import annotations

import json
import pathlib


MOD_ID = 'anachronism'

# Registry base, English name, Japanese name.
COPPER = (
    ('copper_grate', 'Copper Grate', '銅の格子'),
    ('chiseled_copper', 'Chiseled Copper', '模様入りの銅'),
    ('copper_door', 'Copper Door', '銅のドア'),
    ('copper_trapdoor', 'Copper Trapdoor', '銅のトラップドア'),
    ('copper_chain', 'Copper Chain', '銅の鎖'),
    ('copper_bars', 'Copper Bars', '銅の鉄格子'),
    ('copper_lantern', 'Copper Lantern', '銅のランタン'),
    ('copper_bulb', 'Copper Bulb', '銅の電球'),
    ('copper_chest', 'Copper Chest', '銅のチェスト'),
)

# Registry prefix, English prefix, Japanese prefix.
AGES = (
    ('', '', ''),
    ('exposed_', 'Exposed ', '風化した'),
    ('weathered_', 'Weathered ', '錆びた'),
    ('oxidized_', 'Oxidized ', '酸化した'),
)

WOODS = (
    ('oak', 'Oak', 'オーク'),
    ('spruce', 'Spruce', 'トウヒ'),
    ('birch', 'Birch', 'シラカバ'),
    ('jungle', 'Jungle', 'ジャングル'),
    ('acacia', 'Acacia', 'アカシア'),
    ('dark_oak', 'Dark Oak', 'ダークオーク'),
    ('mangrove', 'Mangrove', 'マングローブ'),
    ('cherry', 'Cherry', 'サクラ'),
    ('bamboo', 'Bamboo', '竹'),
    ('crimson', 'Crimson', '真紅'),
    ('warped', 'Warped', '歪んだ'),
)

FIXED = (
    ('copper_torch', 'Copper Torch', '銅の松明'),
    ('copper_wall_torch', 'Copper Wall Torch', '壁に付けられた銅の松明'),
    ('crafter', 'Crafter', '自動作業台'),
    ('straw_bed', 'Straw Bed', 'わらのベッド'),
)


def _id(path: str) -> str:
    return MOD_ID + ':' + path


def _write(path: pathlib.Path, value: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(value, ensure_ascii=False, indent=2) + '\n'
    path.write_bytes(text.encode('utf-8'))


def _write_language(path: pathlib.Path, entries: dict[str, str]) -> None:
    # Preserve translations owned by other parts of the mod.
    merged = {}
    if path.exists():
        merged = json.loads(path.read_text(encoding='utf-8-sig'))
        if not isinstance(merged, dict):
            raise ValueError('Expected a JSON language object: ' + str(path))
    merged.update(entries)
    _write(path, dict(sorted(merged.items())))


def _loot(block: str, item: str, state: dict[str, str] | None = None,
          copy_name: bool = False) -> dict:
    conditions = []
    if state is not None:
        conditions.append({
            'condition': 'minecraft:block_state_property',
            'block': _id(block),
            'properties': state,
        })
    conditions.append({'condition': 'minecraft:survives_explosion'})

    entry = {'type': 'minecraft:item', 'name': _id(item)}
    if copy_name:
        entry['functions'] = [{
            'function': 'minecraft:copy_name',
            'source': 'block_entity',
        }]

    return {
        'type': 'minecraft:block',
        'pools': [{
            'rolls': 1.0,
            'bonus_rolls': 0.0,
            'entries': [entry],
            'conditions': conditions,
        }],
    }


def generate(root: pathlib.Path) -> None:
    root = pathlib.Path(root)
    data = root / 'data'
    loot_dir = data / MOD_ID / 'loot_tables' / 'blocks'
    lang_dir = root / 'assets' / MOD_ID / 'lang'

    en_us = {}
    ja_jp = {}
    loot_tables = {}
    families = {base: [] for base, _, _ in COPPER}
    shelves = []
    tags = {}

    def translate(block: str, en: str, ja: str) -> None:
        key = 'block.' + MOD_ID + '.' + block
        if key in en_us:
            raise ValueError('Duplicate translation: ' + key)
        en_us[key] = en
        ja_jp[key] = ja

    def add_loot(block: str, item: str | None = None,
                 state: dict[str, str] | None = None,
                 copy_name: bool = False) -> None:
        if block in loot_tables:
            raise ValueError('Duplicate loot table: ' + block)
        loot_tables[block] = _loot(
            block, block if item is None else item, state, copy_name
        )

    def tag(namespace: str, kind: str, path: str, blocks: list[str]) -> None:
        key = (namespace, kind, path)
        values = tags.setdefault(key, [])
        for block in blocks:
            value = _id(block)
            if value not in values:
                values.append(value)

    def both(namespace: str, path: str, blocks: list[str]) -> None:
        tag(namespace, 'blocks', path, blocks)
        tag(namespace, 'items', path, blocks)

    # Finish.id(base): wax prefix precedes the weathering prefix.
    for base, base_en, base_ja in COPPER:
        for waxed in (False, True):
            for age_id, age_en, age_ja in AGES:
                block = ('waxed_' if waxed else '') + age_id + base
                en = ('Waxed ' if waxed else '') + age_en + base_en
                ja = ('錆止めされた' if waxed else '') + age_ja + base_ja
                families[base].append(block)
                translate(block, en, ja)
                state = {'half': 'lower'} if base == 'copper_door' else None
                add_loot(block, state=state, copy_name=base == 'copper_chest')

    for wood, wood_en, wood_ja in WOODS:
        block = wood + '_shelf'
        shelves.append(block)
        translate(block, wood_en + ' Shelf', wood_ja + ('棚' if wood == 'warped' else 'の棚'))
        add_loot(block)

    for block, en, ja in FIXED:
        translate(block, en, ja)

    add_loot('copper_torch')
    add_loot('copper_wall_torch', item='copper_torch')
    add_loot('crafter', copy_name=True)
    add_loot('straw_bed', state={'part': 'head'})

    # Tool categories are block tags in 1.20.1. Harvest eligibility for
    # tool-required blocks is checked by the normal block breaking pipeline.
    copper_blocks = [block for family in families.values() for block in family]
    tag('minecraft', 'blocks', 'mineable/pickaxe', copper_blocks + ['crafter'])
    tag('minecraft', 'blocks', 'needs_stone_tool',
        families['copper_grate'] + families['chiseled_copper'])
    tag('minecraft', 'blocks', 'mineable/axe', shelves + ['straw_bed'])

    # Metal doors and trapdoors deliberately do not enter wooden variants.
    both('minecraft', 'doors', families['copper_door'])
    both('minecraft', 'trapdoors', families['copper_trapdoor'])
    both('minecraft', 'beds', ['straw_bed'])
    both('minecraft', 'non_flammable_wood', ['crimson_shelf', 'warped_shelf'])
    tag('minecraft', 'blocks', 'guarded_by_piglins', families['copper_chest'])
    tag('minecraft', 'blocks', 'wall_post_override', ['copper_torch'])

    # Generic Forge chest interoperability without classifying copper as wood.
    both('forge', 'chests', families['copper_chest'])

    # Mod-local family tags have matching block and item membership.
    for base, family in families.items():
        both(MOD_ID, base, family)
    both(MOD_ID, 'shelves', shelves)

    # The wall torch is a block only; its loot references the standing item.
    tag(MOD_ID, 'blocks', 'copper_torches',
        ['copper_torch', 'copper_wall_torch'])
    tag(MOD_ID, 'items', 'copper_torches', ['copper_torch'])

    # Check contract coverage before emitting any generated resources.
    expected = set(copper_blocks) | set(shelves) | {b for b, _, _ in FIXED}
    if len(expected) != 87 or set(loot_tables) != expected:
        raise ValueError('Incomplete or duplicate block registry coverage')
    if any(len(family) != 8 for family in families.values()):
        raise ValueError('Each copper family must contain eight finishes')
    expected_keys = {'block.' + MOD_ID + '.' + b for b in expected}
    if set(en_us) != expected_keys or set(ja_jp) != expected_keys:
        raise ValueError('Incomplete language coverage')
    valid_items = {_id(b) for b in expected if b != 'copper_wall_torch'}
    for table in loot_tables.values():
        for pool in table['pools']:
            for entry in pool['entries']:
                if entry['name'] not in valid_items:
                    raise ValueError('Unknown loot item: ' + entry['name'])
    for (_, kind, path), values in tags.items():
        if kind == 'items' and not set(values).issubset(valid_items):
            raise ValueError('Unknown item in tag: ' + path)

    for block, table in sorted(loot_tables.items()):
        _write(loot_dir / (block + '.json'), table)

    for (namespace, kind, path), values in sorted(tags.items()):
        target = data / namespace / 'tags' / kind / (path + '.json')
        _write(target, {'replace': False, 'values': values})

    _write_language(lang_dir / 'en_us.json', en_us)
    _write_language(lang_dir / 'ja_jp.json', ja_jp)


if __name__ == '__main__':
    import argparse

    parser = argparse.ArgumentParser(
        description='Generate Anachronism loot tables, tags and translations.'
    )
    parser.add_argument('root', type=pathlib.Path,
                        help='Resource root containing assets/ and data/')
    generate(parser.parse_args().root)
