#!/usr/bin/env python3
import itertools as it
import json
import math
import struct
import sys
import zlib
from zipfile import ZipFile

P = 'assets/anachronism/'
NS = 'anachronism:'
D = ('north','east','south','west')
B = ('false','true')
A = ('','exposed_','weathered_','oxidized_')
W = 'oak spruce birch jungle acacia dark_oak mangrove cherry bamboo crimson warped'.split()
errors = []

def require(ok, msg):
    if not ok:
        raise ValueError(msg)

def check(label, fn, *args):
    try:
        return fn(*args)
    except Exception as e:
        errors.append(f'{label}: {type(e).__name__}: {e}')

def unique(pairs):
    d = {}
    for k,v in pairs:
        require(k not in d, 'duplicate key '+k)
        d[k] = v
    return d

def png(buf):
    require(buf[:8] == b'\x89PNG\r\n\x1a\n','signature')
    pos = 8
    parts = []
    header = None
    while True:
        n,t = struct.unpack_from('>I4s',buf,pos)
        pos += 8
        chunk = buf[pos:pos+n]
        crc, = struct.unpack_from('>I',buf,pos+n)
        require(zlib.crc32(t+chunk) == crc,'CRC')
        pos += n+4
        if t == b'IHDR':
            require(header is None and pos == 33,'IHDR')
            header = struct.unpack('>IIBBBBB',chunk)
        elif t == b'IDAT':
            parts.append(chunk)
        elif t == b'IEND':
            require(not n and pos == len(buf),'IEND')
            break
        else:
            require(t[0] & 32 and t != b'tRNS','unsupported PNG chunk')
    w,h,depth,kind,c,f,i = header
    require(0 < w <= 64 and 0 < h <= 64 and (depth,kind,c,f,i)==(8,6,0,0,0),'expected RGBA8 noninterlaced')
    stride = 4*w
    size = (stride+1)*h
    dec = zlib.decompressobj()
    raw = dec.decompress(b''.join(parts),size+1)
    require(len(raw)==size and dec.eof and not dec.unused_data,'zlib length')
    prev = bytearray(stride)
    rows = []
    for off in range(0,size,stride+1):
        mode = raw[off]
        require(mode <= 4,'filter')
        row = bytearray(raw[off+1:off+1+stride])
        for j in range(stride):
            a = row[j-4] if j>=4 else 0
            b = prev[j]
            c = prev[j-4] if j>=4 else 0
            p = a+b-c
            paeth = min((a,b,c),key=lambda v:abs(p-v))
            row[j] = (row[j]+(0,a,b,(a+b)//2,paeth)[mode])&255
        rows.append(row[3::4])
        prev = row
    return rows

def alpha(path,x,y):
    item = path.startswith('item/')
    d = min(x,y,15-x,15-y)
    if path.startswith('models/armor/copper_layer_'):
        return not ((8<=x<16 and 10<=y<=14) or (x>=32 and y<16))
    # Artwork has its own UV islands. Test transparency on model faces below.
    if path.startswith('entity/') or any(k in path for k in
            ('grate', 'bars', 'chain', 'lantern', 'door')):
        return None
    if 'torch' in path:
        return 7<=x<=8 and y>=6
    if path=='block/leaf_litter':
        a,b = x%8,y%8
        return b>0 and (a==3 or (b<7 and abs(a-3)<=min(b,7-b)-x//8))
    if path.startswith('block/'):
        return True
    return None

def image(path,buf):
    rows = png(buf)
    size = (64,32) if path.startswith('models/armor/') else (64,64) if path.startswith('entity/') else (16,16)
    require((len(rows[0]),len(rows))==size,'dimensions')
    require(any(map(any,rows)),'fully transparent')
    for y,row in enumerate(rows):
        for x,v in enumerate(row):
            expected = alpha(path,x,y)
            require((path=='entity/breeze' or v in (0,255)) and (expected is None or v==255*expected),f'alpha ({x},{y})={v}')
    return rows

def default_uv(e,d):
    x,y,z = e['from']
    X,Y,Z = e['to']
    return {'down':[x,16-Z,X,16-z],'up':[x,z,X,Z],
            'north':[16-X,16-Y,16-x,16-y],'south':[x,16-Y,X,16-y],
            'west':[z,16-Y,Z,16-y],'east':[16-Z,16-Y,16-z,16-y]}[d]

def local(ref):
    require(isinstance(ref,str) and ref and not ref.startswith('#'),'invalid resource '+repr(ref))
    if ref.startswith(NS):
        return ref[len(NS):]
    require(':' not in ref or ref.startswith('minecraft:'),'unknown namespace '+ref)
    return None

def inspect_model(name):
    chain = []
    textures = {}
    elements = None
    current = name
    parent = ''
    while current is not None:
        require(current not in chain,'parent cycle '+str(chain))
        chain.append(current)
        obj = models[current]
        for k,v in obj.get('textures',{}).items():
            textures.setdefault(k,v)
        if elements is None and obj.get('elements'):
            elements = obj['elements']
        if 'parent' not in obj:
            break
        parent = obj['parent']
        current = local(parent)
    def resolve(ref):
        seen = []
        while ref.startswith('#'):
            k = ref[1:]
            require(k and k not in seen and k in textures,'unresolved '+str(seen+[k]))
            seen.append(k)
            ref = textures[k]
        path = local(ref)
        if path is not None:
            require(path in images,'missing texture '+path)
            return images[path]
    for k in textures:
        resolve('#'+k)
    base = parent.split(':')[-1]
    slots = {'block/cube_all':'all','item/generated':'layer0','item/handheld':'layer0',
             'block/template_lantern':'lantern','block/template_hanging_lantern':'lantern',
             'block/template_torch':'torch','block/template_torch_wall':'torch',
             'block/cube_column':'side end','block/slab':'top side bottom',
             'block/slab_top':'top side bottom','block/stairs':'top side bottom',
             'block/inner_stairs':'top side bottom','block/outer_stairs':'top side bottom'}
    required = slots.get(base,'')
    if base.startswith('block/door_'):
        required = 'top bottom'
    if base.startswith('block/template_orientable_trapdoor_'):
        required = 'texture'
    for k in required.split():
        resolve('#'+k)
    if base=='block/block':
        require(elements,'missing elements')
    for i,e in enumerate(elements or []):
        require(e['faces'],'empty faces')
        for d,face in e['faces'].items():
            label = f'element {i} {d}'
            uv = face['uv'] if 'uv' in face else default_uv(e,d)
            require(isinstance(uv,list) and len(uv)==4 and all(type(n) in (int,float) and math.isfinite(n) and 0<=n<=16 for n in uv),label+' UV '+repr(uv))
            u,v,U,V = uv
            require(u!=U and v!=V,label+' zero UV')
            rows = resolve(face['texture'])
            if rows is not None:
                a,b = sorted((u,U)); c,f = sorted((v,V))
                require(any(rows[y][x] for y in range(math.floor(c),math.ceil(f)) for x in range(math.floor(a),math.ceil(b))),label+' transparent UV '+str(uv))

def target(n,x=0,y=0):
    return NS+'block/'+n,x%360,y%360

def actual(v):
    return v['model'],v.get('x',0),v.get('y',0)

def oracle(n):
    if n.endswith('copper_bars'):
        parts = states[n]['multipart']
        got = [(tuple(sorted(p.get('when',{}).items())),actual(p['apply'])) for p in parts]
        want = [((),target(n+'_post'))]+[(((d,'true'),),target(n+'_side',0,i*90)) for i,d in enumerate(D)]
        require(sorted(got)==sorted(want),'multipart post/side')
        return
    want = {}
    def add(model=n,x=0,y=0,**props):
        want[tuple(sorted(props.items()))] = target(model,x,y)
    if n.endswith('copper_chain'):
        for a,x,y in [('x',90,90),('y',0,0),('z',90,0)]: add(axis=a,x=x,y=y)
    elif n.endswith('copper_lantern'):
        for h in B: add(n+('_hanging' if h=='true' else ''),hanging=h)
    elif n.endswith('copper_door'):
        for d,h,g,o in it.product(D,('lower','upper'),('left','right'),B):
            opened = o=='true'
            suffix = ('_bottom_' if h=='lower' else '_top_')+g+('_open' if opened else '')
            add(n+suffix,y=90*(D.index(d)-1+((1 if g=='left' else -1) if opened else 0)),facing=d,half=h,hinge=g,open=o)
    elif n.endswith('copper_trapdoor'):
        for d,h,o in it.product(D,('bottom','top'),B):
            x = 180 if h=='top' and o=='true' else 0
            add(n+'_'+('open' if o=='true' else h),x,D.index(d)*90+x,facing=d,half=h,open=o)
    elif n.endswith('copper_bulb'):
        for l,p in it.product(B,B): add(n+('_lit' if l=='true' else '')+('_powered' if p=='true' else ''),lit=l,powered=p)
    elif n=='crafter':
        for d,t,c in it.product(D+('up','down'),B,B):
            add(n+('_triggered' if t=='true' else '')+('_crafting' if c=='true' else ''),{'up':270,'down':90}.get(d,0),D.index(d)*90 if d in D else 0,facing=d,triggered=t,crafting=c)
    elif n.endswith('_shelf'):
        for d,p in it.product(D,B): add(n+('_powered' if p=='true' else ''),y=D.index(d)*90,facing=d,powered=p)
    elif n=='straw_bed':
        for d,p in it.product(D,('head','foot')): add(n+'_'+p,y=D.index(d)*90,facing=d,part=p)
    elif n.endswith('copper_chest') or n=='copper_wall_torch':
        for i,d in enumerate(D): add(y=90*(i-(n=='copper_wall_torch')),facing=d)
    else: add()
    got = {}
    for key,v in states[n]['variants'].items():
        k = tuple(sorted(tuple(s.split('=')) for s in key.split(',') if s))
        require(k not in got,'duplicate state '+key)
        got[k] = actual(v)
    for k,v in want.items(): require(got.get(k)==v,f'state {k} expected {v}, got {got.get(k)}')
    require(got==want,'unexpected state')

def references(obj):
    if isinstance(obj,list):
        for v in obj: references(v)
    if isinstance(obj,dict):
        for k,v in obj.items():
            if k=='model' and isinstance(v,str):
                p = local(v)
                require(p is None or p in models,'missing model '+v)
            references(v)

models,states,images = {},{},{}
def run(path):
    with ZipFile(path) as jar:
        seen = set()
        for info in jar.infolist():
            f = info.filename
            if not f.startswith(P): continue
            require(f not in seen,'duplicate '+f); seen.add(f)
            for folder,ext,out in [('models/','.json',models),('blockstates/','.json',states),('textures/','.png',images)]:
                if f.startswith(P+folder) and f.endswith(ext):
                    require(info.file_size<=1048576,'oversized '+f)
                    k = f[len(P+folder):-len(ext)]
                    buf = jar.read(info)
                    if out is images:
                        out[k] = check(f,image,k,buf)
                    else: out[k] = json.loads(buf,object_pairs_hook=unique)
        lang = json.loads(jar.read(P+'lang/en_us.json'))
    expected = {'crafter','straw_bed','copper_torch','copper_wall_torch'} | {w+'_shelf' for w in W}
    for wax,age,b in it.product(('','waxed_'),A,'copper_grate chiseled_copper copper_chain copper_bars copper_lantern copper_door copper_trapdoor copper_bulb copper_chest'.split()): expected.add(wax+age+b)
    for n in sorted(expected): check(n,oracle,n)
    blocks = expected | {k.split('.')[-1] for k in lang if k.startswith('block.anachronism.')}
    items = blocks | {k.split('.')[-1] for k in lang if k.startswith('item.anachronism.')}
    for n in sorted(blocks-states.keys()): errors.append('missing blockstate '+n)
    for n in sorted(items-{'copper_wall_torch'}):
        if 'item/'+n not in models: errors.append('missing item '+n)
    for n,obj in states.items(): check(n,references,obj)
    for n,obj in models.items():
        check(n,references,obj)
        check(n,inspect_model,n)
    for i in (1,2):
        k = 'models/armor/copper_layer_'+str(i)
        if k not in images: errors.append('missing '+k)

if __name__=='__main__':
    if len(sys.argv)!=2: sys.exit('usage: python3 validate_resources.py MOD.jar')
    check('jar',run,sys.argv[1])
    for e in errors: print(e,file=sys.stderr)
    if errors: sys.exit(1)
    print('OK:',len(states),'blockstates,',len(models),'models,',len(images),'textures')
