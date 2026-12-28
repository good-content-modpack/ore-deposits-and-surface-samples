"""Check a bounded, isolated ore body in saved FULL Anvil chunks (requires nbtlib).
Usage: inspect_body_save.py WORLD FAMILY xmin ymin zmin xmax ymax zmax
The box must enclose a single entire body; don't combine overlapping occurrences.
"""
import argparse
import collections
import functools
import io
import json
import zlib
from pathlib import Path


DIRECTIONS = [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]


def read_chunk(stream, cx, cz, parse):
    stream.seek(4 * (cx % 32 + 32 * (cz % 32)))
    location = stream.read(4)
    if len(location) != 4 or int.from_bytes(location[:3], 'big') < 2 or not location[3]:
        raise ValueError(f'Chunk ({cx}, {cz}) has no valid sector location')
    stream.seek(4096 * int.from_bytes(location[:3], 'big'))
    length = stream.read(4)
    size = int.from_bytes(length, 'big')
    if len(length) != 4 or not 2 <= size <= 4096 * location[3] - 4:
        raise ValueError(f'Chunk ({cx}, {cz}) has an invalid payload length')
    compression = stream.read(1)
    if compression != b'\x02':
        raise ValueError(f'Chunk ({cx}, {cz}) has unsupported compression: {compression!r}')
    payload = stream.read(size - 1)
    if len(payload) != size - 1:
        raise ValueError(f'Chunk ({cx}, {cz}) has a truncated payload')
    tag = parse(io.BytesIO(zlib.decompress(payload)))
    if str(tag.get('Status')) not in ('full', 'minecraft:full'):
        raise ValueError(f'Chunk ({cx}, {cz}) is not FULL: {tag.get("Status")}')
    sections = {}
    for section in tag['sections']:
        if 'block_states' not in section:
            continue
        states = section['block_states']
        palette = [(str(value['Name']), int(value.get('Properties', {}).get('ore_face', -1)))
                   for value in states['palette']]
        sections[int(section['Y'])] = (palette, max(4, (len(palette) - 1).bit_length()),
                                      tuple(map(int, states.get('data', ()))))
    return sections


def inspect_body(chunk, family, bounds, split=None, include_cells=False):
    x0, y0, z0, x1, y1, z1 = bounds
    cells = {}
    counts = collections.Counter()
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            sections = chunk(x // 16, z // 16)
            for y in range(y0, y1 + 1):
                if y // 16 not in sections:
                    continue
                palette, bits, packed = sections[y // 16]
                idx = (y % 16) * 256 + (z % 16) * 16 + x % 16
                per = 64 // bits
                name, slot = palette[0 if len(palette) == 1 else (packed[idx // per] >> ((idx % per) * bits)) & ((1 << bits) - 1)]
                if slot < 0 or not name.partition(':')[2].endswith(family):
                    continue
                if slot >= 3:
                    raise ValueError(f'Unexpected ore_face {slot} at {(x, y, z)} for {name}')
                core = name == 'ore_deposits:core_' + family
                if split is not None and not core:
                    left = 'sandstone' if family == 'embercrown' else 'andesite'
                    right = 'deepslate_' if family == 'ghostpitch' else ''
                    prefix = f'excavated_variants:{left}_' if x < split else f'ore_deposits:{right}'
                    if name != prefix + family:
                        raise ValueError(f'Wrong host at {(x, y, z)}: {name}; expected {prefix + family}')
                cells[x, y, z] = (slot, core)
                counts[name, 'core' if core else 'margin'] += 1
    wrong = sum(core != all((x + dx, y + dy, z + dz) in cells for dx, dy, dz in DIRECTIONS)
                for (x, y, z), (_, core) in cells.items())
    example = next((pos for pos, (_, core) in cells.items() if core), None)
    return {**({'cells': [[*pos, slot, core] for pos, (slot, core) in cells.items()]} if include_cells else {}),
            'count': len(cells), 'by_block_and_role': {' '.join(key): value for key, value in counts.items()},
            'classification_errors': wrong, 'example_core': example}


def require_classification(report, allow_thin):
    if not report['count'] or report['classification_errors'] or (not allow_thin and report['example_core'] is None):
        raise ValueError('Body has no valid cells, has classification errors, or requires an interior cell')


def main():
    import nbtlib

    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--cells', action='store_true', help='Include coordinates and persisted slots for cutaway diagrams.')
    p.add_argument('--allow-thin', action='store_true', help='Allow zero interior cells if the six-neighbor oracle agrees.')
    p.add_argument('--split', type=int, help='Check exact left/right margin hosts at gallery center X.')
    p.add_argument('world', type=Path)
    p.add_argument('family')
    p.add_argument('bounds', type=int, nargs=6)
    args = p.parse_args()

    @functools.lru_cache(None)
    def chunk(cx, cz):
        path = args.world / 'region' / f'r.{cx // 32}.{cz // 32}.mca'
        with path.open('rb') as stream:
            return read_chunk(stream, cx, cz, nbtlib.File.parse)

    report = inspect_body(chunk, args.family, args.bounds, args.split, args.cells)
    print(json.dumps(report, indent=2))
    require_classification(report, args.allow_thin)


if __name__ == '__main__':
    main()
