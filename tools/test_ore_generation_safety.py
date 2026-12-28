import json
from pathlib import Path
import runpy
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

import generate_phase3_resources as processing
import generate_resources as resources
from ore_art_paths import retired_paths


class OreGenerationSafetyTest(unittest.TestCase):
    def test_duplicate_family_rejected_even_with_complete_baseline(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for path in processing.ORE_DIR.glob('*.json'):
                (root / path.name).write_bytes(path.read_bytes())
            self.assertEqual(set(processing.FAMILIES), set(processing.load_definitions(root)))
            original = next(root.glob('*.json'))
            copied = root / 'z-duplicate.json'
            copied.write_bytes(original.read_bytes())
            with self.assertRaisesRegex(ValueError, 'Duplicate family') as reject:
                processing.load_definitions(root)
            self.assertIn(str(copied), str(reject.exception))
            self.assertIn(str(original), str(reject.exception))

    def test_missing_late_bucket_texture_does_not_touch_existing_recipes_or_models(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            assets = root / 'assets/ore_deposits'
            data = root / 'data/ore_deposits'
            lang = assets / 'lang/en_us.json'
            model = assets / 'models/item/ore_chunk_copper_bloom.json'
            recipe = data / 'recipes/compat/create/crushing/ore_chunks/copper_bloom.json'
            for path, text in ((lang, '{}'), (model, 'retained model'), (recipe, 'retained recipe')):
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text)
            def check_texture(_, item):
                if item.endswith('_bucket'):
                    raise FileNotFoundError(item)
            with (patch.object(processing, 'ASSETS', assets), patch.object(processing, 'DATA', data),
                  patch.object(processing, 'RES', root), patch.object(processing, 'require_curated_item_texture', check_texture)):
                with self.assertRaisesRegex(FileNotFoundError, '_bucket'):
                    processing.main()
            self.assertEqual('retained model', model.read_text())
            self.assertEqual('retained recipe', recipe.read_text())
            self.assertEqual('{}', lang.read_text())
            self.assertEqual({lang, model, recipe}, set(root.rglob('*.json')))

    def test_missing_and_empty_surface_definitions_do_not_remove_existing_samples(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            lang = root / 'assets/ore_deposits/lang/en_us.json'
            model = root / 'assets/ore_deposits/models/item/surface_sample_tin_quartz.json'
            paths = root / 'data/ore_deposits/ore_deposits'
            for path, data in ((lang, '{}'), (model, 'old sample')):
                path.parent.mkdir(parents=True)
                path.write_text(data)
            with patch.object(resources, 'RESOURCES', root):
                for create in (False, True):
                    if create:
                        paths.mkdir(parents=True)
                    with self.assertRaisesRegex(ValueError, 'No ore definitions'):
                        resources.generate_surface_samples()
                    self.assertEqual('old sample', model.read_text())
                    self.assertEqual('{}', lang.read_text())

    def test_retired_processing_mode_refuses_before_generation(self):
        result = subprocess.run([sys.executable, '-B', str(processing.ROOT / 'tools/generate_resources.py'),
                                 '--ore-chunks-only'], capture_output=True, text=True)
        self.assertNotEqual(0, result.returncode)
        self.assertIn('generate_phase3_resources.py', result.stderr)

    def test_retired_art_cleanup_only_selects_exact_old_locations(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            expected = {'item/rock_salt_concentrate.png', 'item/ore_chunk_hotstone.png',
                        'block/body/deepslate_hotstone/margin_1_top.png', 'block/surface_sample_evaporite_beds.png'}
            kept = {'item/polished_hotstone.png', 'block/not_hotstone/existing.png',
                    'block/body/not_hotstone/margin_0.png', 'block/rock_salt_concentrate.png'}
            for relative in expected | kept:
                path = root / relative
                path.parent.mkdir(parents=True, exist_ok=True)
                path.touch()
            selected = list(retired_paths(root, ('hotstone', 'evaporite_beds'), 'rock_salt_concentrate'))
            self.assertEqual(expected, {str(path.relative_to(root)) for path in selected})
            for path in selected:
                path.unlink()
            self.assertTrue(all((root / path).is_file() for path in kept))

    def test_final_art_missing_master_preserves_approved_outputs(self):
        source = processing.ROOT / 'art/ore-material/review-09'
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for name in ('proof.py', 'jobs.json'):
                (root / name).write_bytes((source / name).read_bytes())
            sentinel = root / 'faces.json'
            sentinel.write_text('prior reviewed manifest')
            with patch.object(sys, 'argv', [str(root / 'proof.py'), '--final']):
                with self.assertRaisesRegex(SystemExit, 'requires all 19 reviewed masters'):
                    runpy.run_path(str(root / 'proof.py'))
            self.assertEqual('prior reviewed manifest', sentinel.read_text())
            self.assertFalse((root / 'native').exists())


if __name__ == '__main__':
    unittest.main()
