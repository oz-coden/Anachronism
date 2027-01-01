#!/usr/bin/env python3
"""Anachronism machine and furniture resource generator.

Python 3.9+, standard library only.

    python machines.py src/main/resources
    python machines.py --manifest

All generated models use the Minecraft Java 1.20.1 model format.
Texture files are inputs, not outputs. No existing assets are copied.
"""

import argparse
import json
from pathlib import Path


MODID = 'anachronism'
AGES = ('', 'exposed_', 'weathered_', 'oxidized_')
WOODS = (
    'oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak',
    'mangrove', 'cherry', 'bamboo', 'crimson', 'warped',
)
HORIZONTAL = {
    'north': (0, 0),
    'east': (0, 90),
    'south': (0, 180),
    'west': (0, 270),
}
DIRECTIONS = {
    **HORIZONTAL,
    'up': (270, 0),
    'down': (90, 0),
}
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
BOOLS = (False, True)


def _bool(value):
    return 'true' if value else 'false'


def _block(name):
    return MODID + ':block/' + name


def _vanilla(name):
    return 'minecraft:block/' + name


def _finishes(base):
    for waxed in BOOLS:
        for age in AGES:
            yield ('waxed_' if waxed else '') + age + base, age + base


def _bulb_suffix(lit, powered):
    return ('_lit' if lit else '') + ('_powered' if powered else '')


def _crafter_suffix(triggered, crafting):
    return ('_triggered' if triggered else '') + ('_crafting' if crafting else '')


def _rotation(model, rotation=(0, 0)):
    x, y = rotation
    result = {'model': _block(model)}
    if x:
        result['x'] = x
    if y:
        result['y'] = y
    return result


def _box(start, end, textures, *, cull=False, uv=None, omit=()):
    """Build an axis-aligned cuboid with optional per-face textures and UVs."""
    if any(a >= b for a, b in zip(start, end)):
        raise ValueError('Invalid cuboid: ' + repr((start, end)))
    if isinstance(textures, str):
        textures = {face: textures for face in FACES}
    faces = {}
    boundaries = {
        'down': start[1] == 0,
        'up': end[1] == 16,
        'north': start[2] == 0,
        'south': end[2] == 16,
        'west': start[0] == 0,
        'east': end[0] == 16,
    }
    for direction in FACES:
        if direction in omit:
            continue
        face = {'texture': '#' + textures[direction]}
        if cull and boundaries[direction]:
            face['cullface'] = direction
        if uv is not None:
            if isinstance(uv, dict):
                if direction in uv:
                    face['uv'] = list(uv[direction])
            else:
                face['uv'] = list(uv)
        faces[direction] = face
    return {'from': list(start), 'to': list(end), 'faces': faces}


def _six_faces(bottom, top, front, back, side):
    return {
        'down': bottom,
        'up': top,
        'north': front,
        'south': back,
        'west': side,
        'east': side,
    }


def _model(textures, elements, ambient=True):
    return {
        'parent': 'minecraft:block/block',
        'ambientocclusion': ambient,
        'textures': textures,
        'elements': elements,
    }


def _item(parent):
    return {'parent': _block(parent)}


def _write(root, relative, content):
    path = root / 'assets' / MODID / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(content, ensure_ascii=False, indent=2) + '\n'
    path.write_bytes(text.encode('utf-8'))


def _state(root, name, variants):
    _write(root, 'blockstates/' + name + '.json', {'variants': variants})


def _block_model(root, name, content):
    _write(root, 'models/block/' + name + '.json', content)


def _item_model(root, name, content):
    _write(root, 'models/item/' + name + '.json', content)


def _bulbs(root):
    for name, unwaxed in _finishes('copper_bulb'):
        variants = {}
        for lit in BOOLS:
            for powered in BOOLS:
                suffix = _bulb_suffix(lit, powered)
                model_name = name + suffix
                texture = _block(unwaxed + suffix)
                key = 'lit=' + _bool(lit) + ',powered=' + _bool(powered)
                variants[key] = _rotation(model_name)
                _block_model(root, model_name, {
                    'parent': 'minecraft:block/cube_all',
                    'textures': {'all': texture},
                })
        _state(root, name, variants)
        _item_model(root, name, _item(name))


def _chest_model(unwaxed):
    textures = {
        'particle': _block(unwaxed + '_side'),
        'front': _block(unwaxed + '_front'),
        'side': _block(unwaxed + '_side'),
        'back': _block(unwaxed + '_back'),
        'top': _block(unwaxed + '_top'),
        'bottom': _block(unwaxed + '_bottom'),
        'rim': _block(unwaxed + '_rim'),
        'latch': _vanilla('iron_block'),
    }
    body = _six_faces('bottom', 'rim', 'front', 'back', 'side')
    lid = _six_faces('rim', 'top', 'front', 'back', 'side')
    elements = [
        _box((1, 0, 1), (15, 9, 15), body, cull=True),
        _box((1.25, 9, 1.25), (14.75, 9.5, 14.75), 'rim',
             omit=('up', 'down')),
        _box((1, 9.5, 1), (15, 14, 15), lid),
        _box((7, 7, 0), (9, 11, 1), 'latch',
             uv=(6, 5, 8, 9), omit=('south',)),
        _box((3, 8, 15), (5, 11, 15.5), 'rim',
             uv=(3, 5, 5, 8), omit=('north',)),
        _box((11, 8, 15), (13, 11, 15.5), 'rim',
             uv=(11, 5, 13, 8), omit=('north',)),
    ]
    return _model(textures, elements)


def _chests(root):
    for name, unwaxed in _finishes('copper_chest'):
        variants = {
            'facing=' + facing: _rotation(name, rotation)
            for facing, rotation in HORIZONTAL.items()
        }
        _state(root, name, variants)
        _block_model(root, name, _chest_model(unwaxed))
        _item_model(root, name, _item(name))


def _shelf_model(wood, powered):
    planks = _vanilla(wood + '_planks')
    textures = {
        'particle': planks,
        'wood': planks,
        'signal': _vanilla('redstone_block' if powered else 'iron_block'),
    }
    elements = [
        # The open side faces north. The rear board occupies the south edge.
        _box((0, 0, 14), (16, 16, 16), 'wood', cull=True),
        _box((0, 0, 6), (16, 2, 14), 'wood', cull=True,
             omit=('south',)),
        _box((0, 14, 6), (16, 16, 14), 'wood', cull=True,
             omit=('south',)),
        _box((0, 2, 6), (1, 14, 14), 'wood', cull=True,
             omit=('up', 'down', 'south')),
        _box((15, 2, 6), (16, 14, 14), 'wood', cull=True,
             omit=('up', 'down', 'south')),
        # Three equal-width visual bays, left to right from the player.
        _box((5, 2, 7), (6, 14, 14), 'wood',
             omit=('up', 'down', 'south')),
        _box((10, 2, 7), (11, 14, 14), 'wood',
             omit=('up', 'down', 'south')),
        # A recessed-looking metal/redstone state marker on the lower rail.
        _box((6.5, 0.5, 5.75), (9.5, 1.5, 6), 'signal',
             uv=(6, 7, 9, 8), omit=('south',)),
    ]
    return _model(textures, elements)


def _shelves(root):
    for wood in WOODS:
        name = wood + '_shelf'
        variants = {}
        for powered in BOOLS:
            model_name = name + ('_powered' if powered else '')
            _block_model(root, model_name, _shelf_model(wood, powered))
            for facing, rotation in HORIZONTAL.items():
                key = 'facing=' + facing + ',powered=' + _bool(powered)
                variants[key] = _rotation(model_name, rotation)
        _state(root, name, variants)
        _item_model(root, name, _item(name))


def _crafter_model(triggered, crafting):
    signal = '_triggered' if triggered else ''
    active = '_crafting' if crafting else ''
    textures = {
        'particle': _block('crafter_side'),
        'front': _block('crafter_front' + active),
        'back': _block('crafter_back' + signal),
        'side': _block('crafter_side' + signal),
        'top': _block('crafter_top' + active),
        'bottom': _block('crafter_bottom'),
    }
    return _model(textures, [
        _box((0, 0, 0), (16, 16, 16),
             _six_faces('bottom', 'top', 'front', 'back', 'side'),
             cull=True),
    ])


def _crafters(root):
    variants = {}
    for triggered in BOOLS:
        for crafting in BOOLS:
            name = 'crafter' + _crafter_suffix(triggered, crafting)
            _block_model(root, name, _crafter_model(triggered, crafting))
            for facing, rotation in DIRECTIONS.items():
                key = (
                    'facing=' + facing
                    + ',triggered=' + _bool(triggered)
                    + ',crafting=' + _bool(crafting)
                )
                variants[key] = _rotation(name, rotation)
    _state(root, 'crafter', variants)
    _item_model(root, 'crafter', _item('crafter'))


def _bed_textures():
    return {
        'particle': _vanilla('hay_block_side'),
        'straw': _vanilla('hay_block_top'),
        'binding': _vanilla('hay_block_side'),
        'frame': _vanilla('oak_planks'),
        'pillow': _vanilla('white_wool'),
    }


def _bed_elements(part):
    if part not in ('head', 'foot'):
        raise ValueError('Unknown bed part: ' + part)
    head = part == 'head'
    inner = 'south' if head else 'north'
    leg_z = (0, 3) if head else (13, 16)
    straw_faces = _six_faces('straw', 'straw', 'binding', 'binding', 'binding')
    side_uv = {
        'north': (0, 5, 16, 9),
        'south': (0, 5, 16, 9),
        'east': (0, 5, 16, 9),
        'west': (0, 5, 16, 9),
    }
    elements = [
        _box((0, 3, 0), (16, 5, 16), 'frame',
             omit=('up', inner)),
        _box((0, 5, 0), (16, 9, 16), straw_faces,
             uv=side_uv, omit=('down', inner)),
        _box((0, 0, leg_z[0]), (3, 3, leg_z[1]), 'frame',
             omit=('up',)),
        _box((13, 0, leg_z[0]), (16, 3, leg_z[1]), 'frame',
             omit=('up',)),
    ]
    if head:
        elements.append(
            _box((2, 9, 1), (14, 11, 6), 'pillow', omit=('down',))
        )
    return elements


def _default_uv(start, end, direction):
    x1, y1, z1 = start
    x2, y2, z2 = end
    return {
        'down': [x1, 16 - z2, x2, 16 - z1],
        'up': [x1, z1, x2, z2],
        'north': [16 - x2, 16 - y2, 16 - x1, 16 - y1],
        'south': [x1, 16 - y2, x2, 16 - y1],
        'west': [z1, 16 - y2, z2, 16 - y1],
        'east': [16 - z2, 16 - y2, 16 - z1, 16 - y1],
    }[direction]


def _bed_item_model():
    # Both halves are centered around the item model origin. UV coordinates
    # are fixed before translation so the textures remain inside their atlas.
    elements = []
    for part, offset in (('head', -8), ('foot', 8)):
        for element in _bed_elements(part):
            start = element['from']
            end = element['to']
            for direction, face in element['faces'].items():
                if 'uv' not in face:
                    face['uv'] = _default_uv(start, end, direction)
                face.pop('cullface', None)
            start[2] += offset
            end[2] += offset
            elements.append(element)
    result = _model(_bed_textures(), elements)
    result['display'] = {
        'gui': {
            'rotation': [30, 225, 0],
            'translation': [0, 1, 0],
            'scale': [0.45, 0.45, 0.45],
        },
        'ground': {
            'rotation': [0, 0, 0],
            'translation': [0, 3, 0],
            'scale': [0.25, 0.25, 0.25],
        },
        'fixed': {
            'rotation': [0, 180, 0],
            'translation': [0, 0, 0],
            'scale': [0.4, 0.4, 0.4],
        },
        'thirdperson_righthand': {
            'rotation': [75, 45, 0],
            'translation': [0, 2.5, 0],
            'scale': [0.25, 0.25, 0.25],
        },
        'thirdperson_lefthand': {
            'rotation': [75, 45, 0],
            'translation': [0, 2.5, 0],
            'scale': [0.25, 0.25, 0.25],
        },
        'firstperson_righthand': {
            'rotation': [0, 45, 0],
            'translation': [0, 0, 0],
            'scale': [0.3, 0.3, 0.3],
        },
        'firstperson_lefthand': {
            'rotation': [0, 225, 0],
            'translation': [0, 0, 0],
            'scale': [0.3, 0.3, 0.3],
        },
    }
    return result


def _beds(root):
    variants = {}
    for part in ('head', 'foot'):
        name = 'straw_bed_' + part
        _block_model(root, name, _model(_bed_textures(), _bed_elements(part)))
        for facing, rotation in HORIZONTAL.items():
            # Occupancy does not alter this static model.
            key = 'facing=' + facing + ',part=' + part
            variants[key] = _rotation(name, rotation)
    _state(root, 'straw_bed', variants)
    _item_model(root, 'straw_bed', _bed_item_model())


def texture_manifest():
    """Return all texture requirements without writing any resource files."""
    custom = {}
    vanilla = set()

    def add(name, usage):
        path = 'assets/' + MODID + '/textures/block/' + name + '.png'
        custom[path] = usage

    for age in AGES:
        for lit in BOOLS:
            for powered in BOOLS:
                add(
                    age + 'copper_bulb' + _bulb_suffix(lit, powered),
                    'Copper bulb, all six faces; lit=' + _bool(lit)
                    + ', powered=' + _bool(powered),
                )
        for face in ('front', 'side', 'back', 'top', 'bottom', 'rim'):
            add(age + 'copper_chest_' + face, 'Single copper chest: ' + face)

    for name, usage in (
        ('crafter_front', 'Output face, idle'),
        ('crafter_front_crafting', 'Output face, crafting'),
        ('crafter_back', 'Rear face, untriggered'),
        ('crafter_back_triggered', 'Rear face, triggered'),
        ('crafter_side', 'Both side faces, untriggered'),
        ('crafter_side_triggered', 'Both side faces, triggered'),
        ('crafter_top', 'Top grid, idle'),
        ('crafter_top_crafting', 'Top grid, crafting'),
        ('crafter_bottom', 'Bottom face, all states'),
    ):
        add(name, usage)

    for wood in WOODS:
        vanilla.add(_vanilla(wood + '_planks'))
    for name in ('iron_block', 'redstone_block', 'hay_block_side',
                 'hay_block_top', 'white_wool'):
        vanilla.add(_vanilla(name))

    return {
        'format': 'PNG',
        'recommended_size': [16, 16],
        'custom_texture_count': len(custom),
        'custom_textures': dict(sorted(custom.items())),
        'vanilla_texture_references': sorted(vanilla),
        'waxed_uses_unwaxed_textures': True,
    }


def generate(root: Path):
    """Write only the assigned blockstates, block models and item models."""
    root = Path(root)
    _bulbs(root)
    _chests(root)
    _shelves(root)
    _crafters(root)
    _beds(root)


def _main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path, nargs='?',
                        help='Resource root, normally src/main/resources')
    parser.add_argument('--manifest', action='store_true',
                        help='Print the texture manifest as JSON without writing files')
    args = parser.parse_args()
    if args.manifest:
        print(json.dumps(texture_manifest(), ensure_ascii=False, indent=2))
        return
    if args.root is None:
        parser.error('root is required unless --manifest is specified')
    generate(args.root)


if __name__ == '__main__':
    _main()
