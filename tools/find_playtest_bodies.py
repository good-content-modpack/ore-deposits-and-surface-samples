"""Read-only search of a stopped pack save. List actual ore cells, not merely palette entries.
For families using both routes, classify examples by distance to a recorded ADLODS center.
Ghostpitch and Embercrown have exclusive production routes.
"""
import argparse
from collections import Counter, defaultdict
import io
import json
from pathlib import Path
import zlib

import nbtlib
import numpy as np

FAMILIES = ('coal_measures', 'ironstone', 'copper_bloom', 'tin_quartz', 'brassroot',
            'highland_skarn', 'ghostpitch', 'embercrown', 'black_shale')
NAMES = {'coal': 'coal_measures', 'iron': 'ironstone', **{f: f for f in FAMILIES}}
AXIS = np.arange(4096)


def signed(i, bits):
    return (i + (1 << (bits - 1))) % (1 << bits) - (1 << (bits - 1))


def distance(a, b):
    return sum((x - y) ** 2 for x, y in zip(a, b))


def coordinates(hits, x, y, z):
    return np.column_stack((x + hits % 16, y + hits // 256, z + (hits // 16) % 16)).astype(np.int64)


def closest_centers(points, centers):
    """Measure every hit with O(section size) temporary storage, not a hit-by-center matrix."""
    nearest = np.full(len(points), -1, dtype=np.int64)
    distances = np.full(len(points), np.iinfo(np.int64).max, dtype=np.int64)
    for idx, (center, _) in enumerate(centers):
        delta = points - center
        candidate = (delta * delta).sum(axis=1)
        improve = candidate < distances
        nearest[improve] = idx
        distances[improve] = candidate[improve]
    return zip(nearest, distances)


def classify(family, near, d):
    if family == 'embercrown':
        return 'shallow_scatter', {}
    if near is not None and d <= 25:
        return 'near_adlods_center', {'adlods_center': near[0], 'reported_size': near[1]}
    if family == 'ghostpitch':
        return 'adlods_body', {'nearest_adlods_center': near[0]} if near else {'proximity': 'unknown'}
    if near is None:
        return 'unknown_adlods_proximity', {}
    if d > 48 ** 2:
        return 'away_from_adlods', {}
    return None, {}


def inspect(world):
    save = nbtlib.load(world / 'level.dat')
    registry = {str(r['K']) for r in save['fml']['Registries']['minecraft:block']['ids']}
    pairs = {f: sorted(k for k in registry if k.startswith('excavated_variants:') and k.endswith('_' + f)) for f in FAMILIES}
    level = save['Data']
    spawn = tuple(int(level['Spawn' + axis]) for axis in 'XYZ')
    reports = defaultdict(list)
    report_file = world / 'data/large_ore_deposits.dat'
    if report_file.exists():
        for row in nbtlib.load(report_file)['data'].get('generated', []):
            name = str(row['name']).removesuffix('_echo')
            packed = int(row['pos'])
            size = int(row['size'])
            if name in NAMES and size > 0:
                reports[NAMES[name]].append(((signed(packed >> 38, 26), signed(packed, 12), signed(packed >> 12, 26)), size))
    counts, best, clues = defaultdict(Counter), {}, {}
    chunks = 0
    for mca in sorted((world / 'region').glob('r.*.mca')):
        raw = mca.read_bytes()
        for i in range(0, 4096, 4):
            offset = 4096 * int.from_bytes(raw[i:i + 3], 'big')
            if not offset or raw[offset + 4] != 2:
                continue
            length = int.from_bytes(raw[offset:offset + 4], 'big')
            data = zlib.decompress(raw[offset + 5:offset + 4 + length])
            if b'ore_face' not in data and b'surface_sample_' not in data:
                continue
            chunk = nbtlib.File.parse(io.BytesIO(data))
            if str(chunk['Status']) != 'minecraft:full':
                continue
            cx, cz = int(chunk['xPos']) * 16, int(chunk['zPos']) * 16
            has_ore = False
            for section in chunk['sections']:
                blocks = section.get('block_states')
                if not blocks:
                    continue
                palette = blocks['palette']
                selected = []
                for j, row in enumerate(palette):
                    slot = int(row.get('Properties', {}).get('ore_face', -1))
                    block = str(row['Name'])
                    if block.startswith('ore_deposits:surface_sample_'):
                        family = block.split('surface_sample_', 1)[1]
                        if family in FAMILIES:
                            selected.append((j, family, -1, block))
                    elif slot >= 0 and block.startswith(('ore_deposits:', 'excavated_variants:')):
                        family = next((f for f in FAMILIES if block.endswith((':' + f, '_' + f))), None)
                        if family:
                            selected.append((j, family, slot, block))
                if not selected:
                    continue
                bits = max(4, (len(palette) - 1).bit_length())
                per = 64 // bits
                values = ((np.asarray(blocks['data'], dtype=np.int64)[AXIS // per] >> ((AXIS % per) * bits))
                          & ((1 << bits) - 1)) if len(palette) > 1 else np.zeros(4096, dtype=np.int64)
                for index, family, slot, block in selected:
                    hits = np.flatnonzero(values == index)
                    if not len(hits):
                        continue
                    points = coordinates(hits, cx, int(section['Y']) * 16, cz)
                    if slot < 0:
                        pos = tuple(map(int, min(points, key=lambda point: distance(point, spawn))))
                        if family not in clues or distance(pos, spawn) < distance(clues[family], spawn):
                            clues[family] = pos
                        continue
                    has_ore = True
                    core = block == 'ore_deposits:core_' + family
                    counts[family]['core' if core else 'margin'] += len(hits)
                    centers = reports[family] if family != 'embercrown' else []
                    for point, (nearest, d) in zip(points, closest_centers(points, centers)):
                        near = centers[nearest] if nearest >= 0 else None
                        kind, extra = classify(family, near, int(d))
                        if kind is None:
                            continue
                        pos = tuple(map(int, point))
                        rank = (not core, distance(pos, spawn), int(d) if kind in ('near_adlods_center', 'adlods_body') else 0)
                        key = family, kind
                        if key not in best or rank < best[key][0]:
                            best[key] = (rank, {'pos': pos, 'block': block, 'slot': slot, **extra})
            chunks += int(has_ore)
    return {'seed': int(level['WorldGenSettings']['seed']), 'spawn': spawn, 'full_chunks_with_ore': chunks,
            'families': {f: {'observed': dict(counts[f]), 'surface_sample': clues.get(f), 'registered_ev_pairs': pairs[f],
                            'adlods_records': len(reports[f]), **{k: r for (fam, k), (_, r) in best.items() if fam == f}}
                         for f in FAMILIES}}


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('world', type=Path)
    print(json.dumps(inspect(parser.parse_args().world), indent=2))
