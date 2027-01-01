"""Generate the data and model JSON files from the building and tool families."""
import json
from pathlib import Path
import sys

out = Path(sys.argv[1])
ns = 'anachronism:'
lang = {'ja_jp': {}, 'en_us': {}}
blocks = []

def save(path, value):
    target = out / (path + '.json')
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding='utf8', newline='\n')

def asset(path, value):
    save('assets/anachronism/' + path, value)

def recipe(key, value):
    save('data/anachronism/recipes/' + key, value)

def shaped(key, pattern, ingredients, count=1, result=None):
    recipe(key, dict(type='minecraft:crafting_shaped', pattern=pattern,
        key={k:dict(item=v) for k,v in ingredients.items()},
        result=dict(item=result or ns+key, count=count)))

def label(kind, key, ja):
    ident = kind + '.anachronism.' + key
    lang['ja_jp'][ident] = ja
    lang['en_us'][ident] = key.replace('_',' ').title()

def block(key, texture, shape, ja, source, full):
    blocks.append(key)
    label('block', key, ja)
    model = ns+'block/'+key
    tex = ('minecraft:' if texture in ('calcite','tuff') else ns)+'block/'+texture
    def define(suffix, parent):
        keys = {'cube_all':['all'], 'slab':['side','top','bottom'],
                'slab_top':['side','top','bottom']}.get(parent,
                ['wall'] if 'wall' in parent else ['side','top','bottom'])
        asset('models/block/'+key+suffix,dict(parent='minecraft:block/'+parent,
              textures={k:tex for k in keys}))
    def variant(s='', x=0, y=0):
        obj = dict(model=model+s)
        if x: obj['x']=x
        if y%360: obj['y']=y%360
        if x or y%360: obj['uvlock']=True
        return obj
    state = {}
    directions=['north','east','south','west']
    if shape=='wall':
        for suffix in ('post','side','side_tall','inventory'):
            define('_'+suffix,'template_wall_'+suffix if suffix!='inventory' else 'wall_inventory')
        parts=[{'when':{'up':'true'},'apply':variant('_post')}]
        for i,d in enumerate(directions):
            for height,s in [('low','_side'),('tall','_side_tall')]:
                parts.append(dict(when={d:height},apply=variant(s,y=i*90)))
        state['multipart']=parts
    elif shape=='stairs':
        for s in ('','inner_','outer_'):
            define('_'+s[:-1] if s else '',s+'stairs')
        variants={}
        for i,d in enumerate(directions):
            for half in ['bottom','top']:
                for form in ['straight','inner_left','inner_right','outer_left','outer_right']:
                    rot=i*90-90
                    if form.endswith('left'): rot-=90
                    if half=='top' and form!='straight': rot+=90
                    variants[f'facing={d},half={half},shape={form}']=variant(
                        '' if form=='straight' else '_'+form.split('_')[0],180 if half=='top' else 0,rot)
        state['variants']=variants
    elif shape=='slab':
        define('','slab')
        define('_top','slab_top')
        state['variants']={'type=top':variant('_top'),'type=bottom':variant(),
                           'type=double':dict(model=full.replace(':',':block/'))}
    else:
        define('','cube_all')
        state['variants']={'':variant()}
    asset('blockstates/'+key,state)
    asset('models/item/'+key,dict(parent=model+('_inventory' if shape=='wall' else '')))
    entry=dict(type='minecraft:item',name=ns+key)
    if shape=='slab':
        entry['functions']=[{'function':'minecraft:set_count','count':2,
            'conditions':[dict(condition='minecraft:block_state_property',block=ns+key,properties=dict(type='double'))]},
            {'function':'minecraft:explosion_decay'}]
    pool=dict(rolls=1,entries=[entry])
    if shape!='slab': pool['conditions']=[dict(condition='minecraft:survives_explosion')]
    save('data/anachronism/loot_tables/blocks/'+key,dict(type='minecraft:block',pools=[pool]))
    recipe(key+'_cut',dict(type='minecraft:stonecutting',ingredient=dict(item='minecraft:'+source),
                          result=ns+key,count=2 if shape=='slab' else 1))

for base,stem,src,ja in [
    ('snow_bricks','snow_brick','snow_block','雪レンガ'),
    ('packed_ice_bricks','packed_ice_brick','packed_ice','氷塊レンガ'),
    ('polished_tuff','polished_tuff','tuff','磨かれた凝灰岩'),
    ('tuff_bricks','tuff_brick','tuff','凝灰岩レンガ'),
    ('polished_calcite','polished_calcite','calcite','磨かれた方解石'),
    ('calcite','calcite','calcite','方解石'),('tuff','tuff','tuff','凝灰岩')]:
    full=('minecraft:' if src==base else ns)+base
    if src!=base:
        block(base,base,'cube',ja,src,full)
        shaped(base,['##','##'],{'#':ns+'polished_tuff' if base=='tuff_bricks' else 'minecraft:'+src},4)
    for shape,part,rows,num in [('slab','ハーフブロック',['###'],6),
            ('stairs','階段',['#  ','## ','###'],4),('wall','塀',['###','###'],6)]:
        key=stem+'_'+shape
        block(key,base,shape,ja+'の'+part,src,full)
        shaped(key,rows,{'#':full},num)
for key,src,ja,slab in [('chiseled_tuff','tuff','模様入りの凝灰岩','tuff'),
        ('chiseled_tuff_bricks','tuff','模様入りの凝灰岩レンガ','tuff_brick'),
        ('chiseled_packed_ice','packed_ice','模様入りの氷塊','packed_ice_brick')]:
    block(key,key,'cube',ja,src,None)
    shaped(key,['#','#'],{'#':ns+slab+'_slab'})
for tool in ['pickaxe','shovel']:
    save('data/minecraft/tags/blocks/mineable/'+tool,dict(replace=False,
        values=[ns+n for n in blocks if n.startswith('snow')==(tool=='shovel')]))
save('data/minecraft/tags/blocks/walls',dict(replace=False,values=[ns+n for n in blocks if n.endswith('_wall')]))
for key,ja,pattern in [
    ('nugget','銅塊',['#']),('sword','銅の剣',['#','#','|']),
    ('pickaxe','銅のツルハシ',['###',' | ',' | ']),('shovel','銅のシャベル',['#','|','|']),
    ('axe','銅の斧',['##','#|',' |']),('hoe','銅のクワ',['##',' |',' |']),
    ('helmet','銅のヘルメット',['###','# #']),('chestplate','銅のチェストプレート',['# #','###','###']),
    ('leggings','銅のレギンス',['###','# #','# #']),('boots','銅のブーツ',['# #','# #']),
    ('horse_armor','銅の馬鎧',['  #','###','# #'])]:
    name='copper_'+key
    label('item',name,ja)
    handheld='|' in str(pattern)
    asset('models/item/'+name,dict(parent='minecraft:item/'+('handheld' if handheld else 'generated'),
          textures=dict(layer0=ns+'item/'+name)))
    ingredients={'#':'minecraft:copper_ingot'}
    if handheld: ingredients['|']='minecraft:stick'
    shaped(name,pattern,ingredients,9 if key=='nugget' else 1)
shaped('copper_ingot',['###']*3,{'#':ns+'copper_nugget'},1,'minecraft:copper_ingot')
for tag in ['nuggets','nuggets/copper']:
    save('data/forge/tags/items/'+tag,dict(replace=False,values=[ns+'copper_nugget']))
for code,labels in lang.items():
    assert len(labels)==40
    asset('lang/'+code,labels)
assert len(blocks)==len(set(blocks))==29

import data, models, machines, recipes, gear, gear_models, wind_loot
pickaxe = out / 'data/minecraft/tags/blocks/mineable/pickaxe.json'
original = json.loads(pickaxe.read_text(encoding='utf8'))['values']
for generator in (data, models, machines, recipes, gear, gear_models, wind_loot):
    generator.generate(out)
merged = json.loads(pickaxe.read_text(encoding='utf8'))
merged['values'] = sorted(set(original + merged['values']))
pickaxe.write_text(json.dumps(merged, indent=2), encoding='utf8', newline='\n')

import leaf_models
leaf_models.generate(out)
label('block','leaf_litter','落ち葉')
label('item','field_masoned_banner_pattern','旗の模様（レンガ模様）')
label('item','bordure_indented_banner_pattern','旗の模様（縁取りのギザギザ）')
label('entity','copper_golem','銅ゴーレム')
label('entity','cushion_seat','クッションの座席')
label('item','copper_golem_spawn_egg','銅ゴーレムのスポーンエッグ')
asset('models/item/copper_golem_spawn_egg',dict(parent='minecraft:item/template_spawn_egg'))
colors = 'white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split()
ja_colors = '白 橙 赤紫 空 黄 黄緑 桃 灰 薄灰 青緑 紫 青 茶 緑 赤 黒'.split()
for color, jp in zip(colors, ja_colors):
    key=color+'_cushion'
    label('block',key,jp+'色のクッション')
    model=ns+'block/'+key
    asset('blockstates/'+key,{'variants':{'':dict(model=model)}})
    asset('models/item/'+key,dict(parent=model))
    wool='minecraft:block/'+color+'_wool'
    asset('models/block/'+key,dict(parent='minecraft:block/block',textures=dict(particle=wool,wool=wool),
        elements=[{'from':[1,0,1],'to':[15,4,15],'faces':{face:{'texture':'#wool'} for face in ['up','down','north','south','east','west']}}]))
    save('data/anachronism/loot_tables/blocks/'+key,dict(type='minecraft:block',pools=[
        dict(rolls=1,entries=[dict(type='minecraft:item',name=ns+key)],conditions=[dict(condition='minecraft:survives_explosion')])]))
    shaped(key,['SS','WW'],{'S':'minecraft:string','W':'minecraft:'+color+'_wool'},2)
for code, labels in lang.items():
    path=out/'assets/anachronism/lang'/(code+'.json')
    asset('lang/'+code,json.loads(path.read_text(encoding='utf8')) | labels)

# Pass the texture inventory to the pixel art generator.
textures = set()
for path in (out/'assets/anachronism/models').rglob('*.json'):
    for ref in json.loads(path.read_text(encoding='utf8')).get('textures', {}).values():
        if ref.startswith(ns):
            textures.add(ref[len(ns):])
(out/'textures.list').write_text('\n'.join(sorted(textures)),encoding='utf8',newline='\n')
