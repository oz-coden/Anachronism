"""Generate Anachronism leaf litter blockstates and cutout block models.

Texture: anachronism:block/leaf_litter (16x16 RGBA, nearest sampling).
The four 8x8 quadrants contain independent transparent leaf silhouettes:
    upper left  (0, 0)-(8, 8):   broad leaf, tip pointing upward
    upper right (8, 0)-(16, 8):  narrow leaf, tip pointing upward
    lower left  (0, 8)-(8, 16):  lobed leaf, tip pointing upward
    lower right (8, 8)-(16, 16): curled leaf, tip pointing upward
Use opaque colored pixels for veins and blades, and transparent pixels
outside each silhouette. Keep details inside their respective quadrants.

An item model can inherit anachronism:block/leaf_litter_4 directly.
The block models include an overhead GUI transform for flat geometry.
No texture or item model is written by this generator.
"""

import json
import pathlib


_NAMESPACE = 'anachronism'
_TEXTURE = 'anachronism:block/leaf_litter'

# UV coordinates use the standard Minecraft 0..16 texture coordinate space.
_UVS = (
    (0, 0, 8, 8),
    (8, 0, 16, 8),
    (0, 8, 8, 16),
    (8, 8, 16, 16),
)

# Each additional amount retains every earlier cluster. The first cluster
# occupies the northwestern area; subsequent clusters fill the diagonals.
# Entries: center X, center Z, width, depth, height, sprite, UV turn, yaw.
_CLUSTERS = (
    (
        (4.25, 4.25, 6.0, 6.0, 0.125, 0, 0, -22.5),
        (6.25, 6.0, 4.0, 4.5, 0.1875, 1, 90, 22.5),
    ),
    (
        (11.75, 11.75, 6.0, 6.0, 0.25, 2, 180, 22.5),
        (9.75, 10.0, 4.5, 4.0, 0.3125, 3, 270, -22.5),
    ),
    (
        (11.5, 4.25, 6.0, 5.5, 0.375, 1, 90, -22.5),
        (10.0, 6.5, 4.5, 4.0, 0.4375, 0, 180, 22.5),
    ),
    (
        (4.25, 11.5, 5.5, 6.0, 0.5, 3, 270, 22.5),
        (6.25, 9.5, 4.0, 4.5, 0.5625, 2, 0, -22.5),
    ),
)

_FACINGS = (
    ('north', 0),
    ('east', 90),
    ('south', 180),
    ('west', 270),
)


def _leaf(cx: float, cz: float, width: float, depth: float,
          height: float, sprite: int, turn: int, yaw: float) -> dict:
    """Build a two-sided, zero-thickness leaf with independent UV rotation."""
    u0, v0, u1, v1 = _UVS[sprite]
    return {
        'from': [cx - width / 2, height, cz - depth / 2],
        'to': [cx + width / 2, height, cz + depth / 2],
        'rotation': {
            'origin': [cx, height, cz],
            'axis': 'y',
            'angle': yaw,
            'rescale': False,
        },
        'shade': False,
        'faces': {
            'up': {
                'uv': [u0, v0, u1, v1],
                'texture': '#leaf',
                'rotation': turn,
            },
            'down': {
                'uv': [u0, v1, u1, v0],
                'texture': '#leaf',
                'rotation': (-turn) % 360,
            },
        },
    }


def _model(amount: int) -> dict:
    elements = [
        _leaf(*leaf)
        for cluster in _CLUSTERS[:amount]
        for leaf in cluster
    ]
    return {
        'parent': 'minecraft:block/block',
        'render_type': 'minecraft:cutout',
        'ambientocclusion': False,
        'textures': {
            'particle': _TEXTURE,
            'leaf': _TEXTURE,
        },
        'display': {
            'gui': {
                'rotation': [90, 0, 0],
                'translation': [0, 0, 0],
                'scale': [1, 1, 1],
            },
            'ground': {
                'rotation': [0, 0, 0],
                'translation': [0, 3, 0],
                'scale': [0.5, 0.5, 0.5],
            },
            'fixed': {
                'rotation': [90, 0, 0],
                'translation': [0, 0, 7.5],
                'scale': [1, 1, 1],
            },
        },
        'elements': elements,
    }


def _blockstate() -> dict:
    variants = {}
    for amount in range(1, 5):
        for facing, rotation in _FACINGS:
            key = f'amount={amount},facing={facing}'
            variant = {
                'model': f'{_NAMESPACE}:block/leaf_litter_{amount}',
            }
            if rotation:
                variant['y'] = rotation
            variants[key] = variant
    return {'variants': variants}


def _write_json(path: pathlib.Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, ensure_ascii=False, indent=2, allow_nan=False)
    path.write_text(text + '\n', encoding='utf-8', newline='\n')


def generate(root: pathlib.Path) -> None:
    """Write exactly one blockstate and four block models below root."""
    assets = root / 'assets' / _NAMESPACE
    _write_json(assets / 'blockstates' / 'leaf_litter.json', _blockstate())
    for amount in range(1, 5):
        path = assets / 'models' / 'block' / f'leaf_litter_{amount}.json'
        _write_json(path, _model(amount))
