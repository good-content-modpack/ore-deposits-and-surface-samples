"""Exact ownership scope for retired ore assets, independent of image libraries."""


def retired_paths(textures, families, concentrate):
    def require_local(directory):
        parent = textures
        if parent.is_symlink():
            raise ValueError(f'Unsafe retired art directory: {parent}')
        for part in directory.relative_to(textures).parts:
            parent /= part
            if parent.is_symlink():
                raise ValueError(f'Unsafe retired art directory: {parent}')

    paths = {textures / f'item/{concentrate}.png'}
    for family in families:
        paths.add(textures / f'block/surface_sample_{family}.png')
        paths.update(textures / f'item/{prefix}{family}.png'
                     for prefix in ('ore_chunk_', 'small_ore_chunk_', 'crushed_', 'rinsed_'))
        for folder in (family, f'deepslate_{family}', f'core_{family}', f'overlays/{family}'):
            directory = textures / 'block/body' / folder
            require_local(directory)
            paths.update(directory.glob('*.png'))
    for path in sorted(paths):
        require_local(path.parent)
        if path.is_file() or path.is_symlink():
            yield path
