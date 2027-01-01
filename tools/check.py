"""Check the resource graph of a built Anachronism jar."""
import json
import sys
from zipfile import ZipFile

with ZipFile(sys.argv[1]) as jar:
    assert jar.testzip() is None
    names = set(jar.namelist())
    data = {n: json.loads(jar.read(n)) for n in names if n.endswith('.json')}
    prefix = 'assets/anachronism/'
    ja = data[prefix+'lang/ja_jp.json']
    assert ja.keys() == data[prefix+'lang/en_us.json'].keys()
    ids = {k.split('.')[-1] for k in ja if k.startswith(('block.', 'item.'))}
    assert len(ids) == 158
    for k in ja:
        if not k.startswith(('block.', 'item.')):
            continue
        item = k.split('.')[-1]
        if item != "copper_wall_torch": assert prefix+'models/item/'+item+'.json' in data
        if k.startswith('block.'):
            assert prefix+'blockstates/'+item+'.json' in data
            assert 'data/anachronism/loot_tables/blocks/'+item+'.json' in data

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
                        assert path in ids or path in {'bundle_dye', 'breeze_room', 'breeze'}, path
                inspect(v)

    for obj in data.values():
        inspect(obj)
    recipes = [v for n,v in data.items() if '/recipes/' in n]
    assert len(recipes)==195
    assert sum(r['type']=='minecraft:stonecutting' for r in recipes)==61
    assert all('com/oz_coden/anachronism/' + c + '.class' in names
               for c in ['Anachronism','ExtraMasonry','BrickCatalog','CopperEquipment'])
    print(len(ids), 'IDs,',len(data),'JSON files,',len(recipes),'recipes checked')
