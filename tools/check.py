"""Check the resource graph of a built Anachronism jar."""
import json
import sys
from zipfile import ZipFile

if not __debug__:
    raise RuntimeError('Resource checks require Python assertions')

with ZipFile(sys.argv[1]) as jar:
    assert jar.testzip() is None
    entries = jar.namelist()
    names = set(entries)
    assert len(names) == len(entries), 'Duplicate jar entries'
    assert 'textures.list' not in names, 'Generator inventory packaged in jar'
    data = {n: json.loads(jar.read(n)) for n in sorted(names) if n.endswith('.json')}
    prefix = 'assets/anachronism/'
    ja = data[prefix+'lang/ja_jp.json']
    assert ja.keys() == data[prefix+'lang/en_us.json'].keys()
    ids = {k.split('.')[-1] for k in ja if k.startswith(('block.', 'item.'))}
    assert len(ids) == 178
    for k in ja:
        if not k.startswith(('block.', 'item.')):
            continue
        item = k.split('.')[-1]
        if item != "copper_wall_torch": assert prefix+'models/item/'+item+'.json' in data
        if k.startswith('block.'):
            assert prefix+'blockstates/'+item+'.json' in data
            assert 'data/anachronism/loot_tables/blocks/'+item+'.json' in data

    for required in ('chests/breeze_room','entities/breeze'):
        assert 'data/anachronism/loot_tables/'+required+'.json' in data
    for required in ('breeze','copper_golem','horse/armor/horse_armor_netherite'):
        assert prefix+'textures/entity/'+required+'.png' in names
    for name, obj in data.items():
        if '/tags/blocks/' in name or '/tags/items/' in name:
            for entry in obj['values']:
                ref = entry if isinstance(entry,str) else entry['id']
                if ref.startswith('anachronism:'):
                    assert ref.split(':')[1] in ids, (name,ref)
    assert 'anachronism:polished_tuff' in data['data/minecraft/tags/blocks/mineable/pickaxe.json']['values']

    def inspect(value):
        if isinstance(value, list):
            for v in value:
                inspect(v)
        if isinstance(value, dict):
            for key,v in value.items():
                if key != 'group' and isinstance(v,str) and v.startswith('anachronism:'):
                    path = v.split(':')[1]
                    if key in ('model','parent'):
                        assert prefix+'models/'+path+'.json' in data, path
                    elif '/' in path and key not in ('tag', 'name'):
                        assert prefix+'textures/'+path+'.png' in names, path
                    else:
                        assert path in ids or path in {'bundle_dye', 'breeze_room', 'breeze', 'fallen_log'}, path
                inspect(v)

    sound_file = prefix + 'sounds.json'
    events = data[sound_file]

    def check_sound(event, trail):
        assert event not in trail, ('recursive sound', event)
        assert events[event]['sounds'], event
        for ref in events[event]['sounds']:
            key = ref if isinstance(ref, str) else ref['name']
            if key.startswith('minecraft:'):
                continue
            assert key.startswith('anachronism:'), key
            path = key.split(':')[1]
            if isinstance(ref, dict) and ref.get('type') == 'event':
                check_sound(path, trail + [event])
            else:
                assert prefix + 'sounds/' + path + '.ogg' in names, path

    for event in events:
        check_sound(event, [])
    for filename, obj in data.items():
        if filename != sound_file:
            inspect(obj)
    recipes = [v for n,v in data.items() if '/recipes/' in n]
    assert len(recipes)==214
    assert sum(r['type']=='minecraft:stonecutting' for r in recipes)==61
    assert all('com/oz_coden/anachronism/' + c + '.class' in names
               for c in ['Anachronism','ExtraMasonry','BrickCatalog','CopperEquipment'])
    print(len(ids), 'IDs,',len(data),'JSON files,',len(recipes),'recipes checked')
