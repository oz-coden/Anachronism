from __future__ import annotations

import argparse
import json
from pathlib import Path


MODID = 'anachronism'
AGES = ('', 'exposed_', 'weathered_', 'oxidized_')
BASES = (
    'copper_grate',
    'chiseled_copper',
    'copper_chain',
    'copper_bars',
    'copper_lantern',
    'copper_door',
    'copper_trapdoor',
)
DIRECTIONS = ('north', 'east', 'south', 'west')
CUTOUT = 'minecraft:cutout'


def finish_id(base: str, age: str, waxed: bool) -> str:
    return ('waxed_' if waxed else '') + age + base


def block_ref(name: str) -> str:
    return f'{MODID}:block/{name}'


def item_ref(name: str) -> str:
    return f'{MODID}:item/{name}'


def texture_manifest() -> tuple[str, ...]:
    paths = set()
    prefix = f'assets/{MODID}/textures'
    for age in AGES:
        for base in BASES:
            name = age + base
            if base == 'copper_door':
                paths.add(f'{prefix}/block/{name}_bottom.png')
                paths.add(f'{prefix}/block/{name}_top.png')
            else:
                paths.add(f'{prefix}/block/{name}.png')
            if base in ('copper_chain', 'copper_lantern', 'copper_door'):
                paths.add(f'{prefix}/item/{name}.png')
    paths.add(f'{prefix}/block/copper_torch.png')
    return tuple(sorted(paths))


class Resources:
    def __init__(self, root: Path) -> None:
        self.assets = root / 'assets' / MODID
        self.written = set()

    def write(self, folder: str, name: str, data: dict) -> None:
        path = self.assets / folder / f'{name}.json'
        if path in self.written:
            raise ValueError(f'Duplicate resource: {path}')
        self.written.add(path)
        path.parent.mkdir(parents=True, exist_ok=True)
        text = json.dumps(data, ensure_ascii=False, indent=2) + '\n'
        path.write_text(text, encoding='utf-8')

    def state(self, name: str, data: dict) -> None:
        self.write('blockstates', name, data)

    def block(self, name: str, data: dict) -> None:
        self.write('models/block', name, data)

    def item(self, name: str, data: dict) -> None:
        self.write('models/item', name, data)

    def block_item(self, name: str, model: str) -> None:
        self.item(name, {'parent': block_ref(model)})

    def flat_item(self, name: str, texture: str) -> None:
        self.item(name, {
            'parent': 'minecraft:item/generated',
            'textures': {'layer0': texture},
        })


def variant(name: str, x: int = 0, y: int = 0) -> dict:
    result = {'model': block_ref(name)}
    if x % 360:
        result['x'] = x % 360
    if y % 360:
        result['y'] = y % 360
    return result


def single_state(out: Resources, name: str) -> None:
    out.state(name, {'variants': {'': variant(name)}})


def textured_model(parent: str, textures: dict, cutout: bool = False) -> dict:
    data = {
        'parent': f'minecraft:block/{parent}',
        'textures': textures,
    }
    if cutout:
        data['render_type'] = CUTOUT
    return data


def cube(out: Resources, name: str, texture: str, cutout: bool) -> None:
    single_state(out, name)
    out.block(name, textured_model(
        'cube_all', {'all': block_ref(texture)}, cutout
    ))
    out.block_item(name, name)


def chain(out: Resources, name: str, texture: str) -> None:
    out.state(name, {'variants': {
        'axis=x': variant(name, x=90, y=90),
        'axis=y': variant(name),
        'axis=z': variant(name, x=90),
    }})
    elements = []
    for angle, u in ((45, 0), (-45, 3)):
        elements.append({
            'from': [6.5, 0, 8],
            'to': [9.5, 16, 8],
            'rotation': {
                'origin': [8, 8, 8],
                'axis': 'y',
                'angle': angle,
                'rescale': False,
            },
            'shade': False,
            'faces': {
                'north': {'uv': [u, 0, u + 3, 16], 'texture': '#chain'},
                'south': {'uv': [u + 3, 0, u, 16], 'texture': '#chain'},
            },
        })
    out.block(name, {
        'parent': 'minecraft:block/block',
        'ambientocclusion': False,
        'render_type': CUTOUT,
        'textures': {
            'particle': block_ref(texture),
            'chain': block_ref(texture),
        },
        'elements': elements,
    })
    out.flat_item(name, item_ref(texture))


def bars_face(uv: list[int], cull: str | None = None) -> dict:
    face = {'uv': uv, 'texture': '#bars'}
    if cull is not None:
        face['cullface'] = cull
    return face


def bars(out: Resources, name: str, texture: str) -> None:
    post = name + '_post'
    side = name + '_side'
    parts = [{'apply': variant(post)}]
    for index, direction in enumerate(DIRECTIONS):
        parts.append({
            'when': {direction: 'true'},
            'apply': variant(side, y=index * 90),
        })
    out.state(name, {'multipart': parts})
    common = {
        'parent': 'minecraft:block/block',
        'ambientocclusion': False,
        'render_type': CUTOUT,
        'textures': {
            'particle': block_ref(texture),
            'bars': block_ref(texture),
        },
    }
    post_faces = {
        direction: bars_face([7, 0, 9, 16])
        for direction in DIRECTIONS
    }
    post_faces['up'] = bars_face([7, 0, 9, 2], 'up')
    post_faces['down'] = bars_face([7, 14, 9, 16], 'down')
    out.block(post, {
        **common,
        'elements': [{
            'from': [7, 0, 7],
            'to': [9, 16, 9],
            'faces': post_faces,
        }],
    })
    out.block(side, {
        **common,
        'elements': [{
            'from': [7, 0, 0],
            'to': [9, 16, 7],
            'faces': {
                'west': bars_face([0, 0, 7, 16]),
                'east': bars_face([9, 0, 16, 16]),
                'up': bars_face([7, 0, 9, 7], 'up'),
                'down': bars_face([7, 9, 9, 16], 'down'),
            },
        }],
    })
    out.flat_item(name, block_ref(texture))


def lantern(out: Resources, name: str, texture: str) -> None:
    hanging = name + '_hanging'
    out.state(name, {'variants': {
        'hanging=false': variant(name),
        'hanging=true': variant(hanging),
    }})
    textures = {'lantern': block_ref(texture)}
    out.block(name, textured_model('template_lantern', textures, True))
    out.block(hanging, textured_model(
        'template_hanging_lantern', textures, True
    ))
    out.flat_item(name, item_ref(texture))


def door(out: Resources, name: str, texture: str) -> None:
    textures = {
        'bottom': block_ref(texture + '_bottom'),
        'top': block_ref(texture + '_top'),
    }
    for section in ('bottom', 'top'):
        for hinge in ('left', 'right'):
            for opened in (False, True):
                suffix = f'{section}_{hinge}' + ('_open' if opened else '')
                out.block(
                    f'{name}_{suffix}',
                    textured_model(f'door_{suffix}', textures, True),
                )
    variants = {}
    rotations = {'east': 0, 'south': 90, 'west': 180, 'north': 270}
    for facing, rotation in rotations.items():
        for half, section in (('lower', 'bottom'), ('upper', 'top')):
            for hinge in ('left', 'right'):
                for opened in (False, True):
                    open_value = 'true' if opened else 'false'
                    key = (
                        f'facing={facing},half={half},hinge={hinge},'
                        f'open={open_value}'
                    )
                    suffix = f'{section}_{hinge}' + ('_open' if opened else '')
                    y = rotation
                    if opened:
                        y += 90 if hinge == 'left' else -90
                    variants[key] = variant(f'{name}_{suffix}', y=y)
    out.state(name, {'variants': variants})
    out.flat_item(name, item_ref(texture))


def trapdoor(out: Resources, name: str, texture: str) -> None:
    textures = {'texture': block_ref(texture)}
    for section in ('bottom', 'top', 'open'):
        out.block(
            f'{name}_{section}',
            textured_model(
                f'template_orientable_trapdoor_{section}', textures, True
            ),
        )
    variants = {}
    for index, facing in enumerate(DIRECTIONS):
        rotation = index * 90
        for half in ('bottom', 'top'):
            closed_key = f'facing={facing},half={half},open=false'
            open_key = f'facing={facing},half={half},open=true'
            variants[closed_key] = variant(f'{name}_{half}', y=rotation)
            if half == 'top':
                variants[open_key] = variant(
                    name + '_open', x=180, y=rotation + 180
                )
            else:
                variants[open_key] = variant(name + '_open', y=rotation)
    out.state(name, {'variants': variants})
    out.block_item(name, name + '_bottom')


def torches(out: Resources) -> None:
    standing = 'copper_torch'
    wall = 'copper_wall_torch'
    textures = {'torch': block_ref(standing)}
    single_state(out, standing)
    out.block(standing, textured_model('template_torch', textures, True))
    out.block(wall, textured_model('template_torch_wall', textures, True))
    rotations = {'east': 0, 'south': 90, 'west': 180, 'north': 270}
    out.state(wall, {'variants': {
        f'facing={facing}': variant(wall, y=rotation)
        for facing, rotation in rotations.items()
    }})
    out.flat_item(standing, block_ref(standing))


def generate(root: Path) -> None:
    out = Resources(root)
    for age in AGES:
        for waxed in (False, True):
            for base in BASES:
                name = finish_id(base, age, waxed)
                texture = finish_id(base, age, False)
                if base == 'copper_grate':
                    cube(out, name, texture, True)
                elif base == 'chiseled_copper':
                    cube(out, name, texture, False)
                elif base == 'copper_chain':
                    chain(out, name, texture)
                elif base == 'copper_bars':
                    bars(out, name, texture)
                elif base == 'copper_lantern':
                    lantern(out, name, texture)
                elif base == 'copper_door':
                    door(out, name, texture)
                elif base == 'copper_trapdoor':
                    trapdoor(out, name, texture)
                else:
                    raise ValueError(f'Unsupported block: {base}')
    torches(out)


def main() -> None:
    parser = argparse.ArgumentParser(
        description='Generate Anachronism copper decorative block resources.'
    )
    parser.add_argument(
        'root', nargs='?', type=Path, default=Path('src/main/resources'),
        help='Resource root containing the assets directory',
    )
    parser.add_argument(
        '--manifest', action='store_true',
        help='Print required texture paths without writing resources',
    )
    args = parser.parse_args()
    if args.manifest:
        for path in texture_manifest():
            print(path)
    else:
        generate(args.root)


if __name__ == '__main__':
    main()
