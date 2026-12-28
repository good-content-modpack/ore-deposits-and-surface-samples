"""Review 06: shrink existing stone inclusions, keeping previously exposed mineral art untouched."""
from pathlib import Path
import hashlib
import json
import random
from PIL import Image, ImageDraw, ImageFont

root = Path(__file__).resolve().parent
prev = root.parent / 'review-05'
bare = root.parent / 'review-03'
versions = ('v1', 'v2', 'v3')


def anthracite(rgb):
    r, g, b = rgb
    light = .2126*r + .7152*g + .0722*b
    shade = 6 + .19*max(0, light-25)
    return tuple(max(0, min(255, round(k))) for k in
                 (light-.68*shade, light+.18*shade, light+(.36-.003*max(0, light-38))*shade))


def smaller(coords, seed):
    if len(coords) != 51:
        raise ValueError(f'{seed}: expected 51 original host texels, got {len(coords)}')
    rng = random.Random(seed)
    rank = {p: rng.random() for p in sorted(coords)}
    def neighbors(p):
        return {((p[0]+dx)%16, (p[1]+dy)%16) for dx, dy in ((0,1), (0,-1), (1,0), (-1,0))}
    todo, groups = set(coords), []
    while todo:
        group = {min(todo)}
        front = group.copy()
        while front:
            front = set().union(*(neighbors(p) for p in front)) & (todo-group)
            group.update(front)
        groups.append(group)
        todo -= group
    sizes = [len(g)*26//51 for g in groups]
    order = sorted(range(len(groups)), key=lambda i: (len(groups[i])*26%51, rank[min(groups[i])]), reverse=True)
    for i in order[:26-sum(sizes)]:
        sizes[i] += 1
    keep = set()
    for group, n in zip(groups, sizes):
        k = set()
        while len(k) < n:
            k.add(max(group-k, key=lambda p: (len(neighbors(p)&k), len(neighbors(p)&group), rank[p])))
        keep |= k
    if len(keep) != 26 or not keep <= coords:
        raise ValueError(f'{seed}: invalid reduced host mask')
    return keep


def load_host(hostpath, expected):
    if hashlib.sha256(hostpath.read_bytes()).hexdigest() != expected:
        raise ValueError(f'{hostpath}: tracked stone host digest mismatch')
    host = Image.open(hostpath).convert('RGB')
    if host.size != (16, 16):
        raise ValueError(f'{hostpath}: expected 16×16 host, got {host.size}')
    return host


def main():
    meta = json.loads((prev/'manifest.json').read_text())
    hostpath = root.parents[2]/'art/host-textures/minecraft-1.20.1/stone.png'
    host = load_host(hostpath, meta['host_sha256'])
    names = list(meta['variants']['v1'])
    sheet = Image.open(prev/'ore-art-review.png').convert('RGB')
    pending = []
    for j, v in enumerate(versions):
        for i, name in enumerate(names):
            f, rim = f'{name}_solid.png', f'{name}_margin.png'
            old = Image.open(prev/v/'16x16'/f).convert('RGB')
            source_mask = Image.open(prev/v/'host-masks'/f'{name}.png')
            original = Image.open(bare/v/'16x16'/f).convert('RGB')
            if any(im.size != (16, 16) for im in (old, source_mask, original)):
                raise ValueError(f'{v}/{name}: input dimensions differ from 16×16')
            new = old.copy()
            coords = {(x,y) for y in range(16) for x in range(16) if source_mask.getpixel((x,y))}
            keep = smaller(coords, v+name)
            mask = Image.new('L', (16,16))
            for p in keep:
                if new.getpixel(p) != host.getpixel(p):
                    raise ValueError(f'{v}/{name}: retained host differs at {p}')
                mask.putpixel(p,255)
            for p in coords-keep:
                rgb = original.getpixel(p)
                new.putpixel(p, anthracite(rgb) if name=='coal_measures' else rgb)
            if name=='ironstone' and not all(tuple(p) not in coords and new.getpixel(tuple(p))==old.getpixel(tuple(p))
                    for p in meta['retouch'][v]['rust_texels']):
                raise ValueError(f'{v}/{name}: magnetite rust changed')
            if name=='coal_measures' and not all(new.getpixel((x,y))==anthracite(original.getpixel((x,y)))
                    for y in range(16) for x in range(16) if (x,y) not in keep):
                raise ValueError(f'{v}/{name}: anthracite changed')
            if mask.histogram()[255] != 26:
                raise ValueError(f'{v}/{name}: wrong final host-mask count')
            pending.append((root/v/'16x16'/rim, (prev/v/'16x16'/rim).read_bytes()))
            pending.extend(((root/v/'host-masks'/f'{name}.png', mask), (root/v/'16x16'/f, new)))
            sheet.paste(new.resize((112,112), Image.Resampling.NEAREST),(30+i%4*432+53+j*120,168+i//4*404+237))
            meta['variants'][v][name].update(core_host_texels=26,core_original_texels=230)
        meta['retouch'][v]['core_host_texels']=26
    meta.update(source=str(prev), host=hostpath.relative_to(root.parents[2]).as_posix(),
                study='10% host cores — shrink existing stone patches, retain rust flecks and anthracite')
    draw=ImageDraw.Draw(sheet)
    draw.rectangle((0,0,1775,159),fill='#101516')
    def text(x,y,s,n,col,face):
        draw.text((x,y),s,font=ImageFont.truetype('Liberation'+face+'.ttf',n),fill=col)
    text(40,20,'BETTER ORE GEOLOGY     /     MATERIAL STUDIES     06',19,'#e1ae78','Mono-Bold')
    text(38,51,'Cores with 10% host stone',43,'#edf0e8','Sans-Bold')
    text(40,113,'Same margins above.  Below: 26 stone texels per core, with the anthracite sheen and magnetite rust flecks intact.',22,'#a8b8b6','Sans-Regular')
    for path, payload in pending:
        path.parent.mkdir(parents=True, exist_ok=True)
        if isinstance(payload, bytes):
            path.write_bytes(payload)
        else:
            payload.save(path)
    (root/'manifest.json').write_text(json.dumps(meta,indent=2)+'\n')
    sheet.save(root/'ore-art-review.png')
    print('Verified 24 cores at 26/256 and 24 unchanged margins.')


if __name__=='__main__':
    main()
