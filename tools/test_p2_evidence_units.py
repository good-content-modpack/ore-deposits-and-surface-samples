"""Small parser and process-boundary controls. No real world, process group, or Forge run."""
import json
from pathlib import Path
import signal
import subprocess
import tempfile
import unittest
from unittest.mock import Mock, patch
import zlib

import numpy as np
from PIL import Image, PngImagePlugin

import check_subwild_chunks as subwild
import find_playtest_bodies as bodies
import run_exposure_probe as exposure


class EvidenceUnits(unittest.TestCase):
    def test_state_rotations_count_in_host_and_variant_slots(self):
        palette = ['minecraft:air', 'variant', 'variant', 'host', 'host']
        values = np.zeros((4, 4, 4), dtype=np.uint8)
        values[1, 1, 1] = 1
        values[2, 1, 1] = 2
        values[1, 1, 2] = values[2, 1, 2] = 4
        neighbors = [values[:-2,1:-1,1:-1], values[2:,1:-1,1:-1], values[1:-1,:-2,1:-1],
                     values[1:-1,2:,1:-1], values[1:-1,1:-1,:-2], values[1:-1,1:-1,2:]]
        self.assertEqual((2, 2), subwild.count_variant(values, neighbors,
                        np.logical_or.reduce([v == 0 for v in neighbors]), palette, 'variant', 'host'))

    def test_unsupported_region_type_names_offending_slot(self):
        with self.assertRaisesRegex(ValueError, 'r.0.0.mca slot 4: expected zlib'):
            subwild.read_chunk(b'\x00\x00\x00\x01\x03', 0, 'r.0.0.mca slot 4')

    def test_classifies_hits_before_choosing_examples_and_missing_is_not_far(self):
        points = np.array([(i, 0, 0) for i in (0, 1, 2, 3, 4, 5, 6, 100)])
        center = (100, 0, 0), 10
        distances = list(bodies.closest_centers(points, [center]))
        self.assertTrue(all(d > 25 for _, d in distances[:-1]))
        self.assertEqual(bodies.classify('tin_quartz', center, distances[-1][1])[0], 'near_adlods_center')
        self.assertEqual(bodies.classify('tin_quartz', None, 10**12)[0], 'unknown_adlods_proximity')

    def test_population_requires_an_actual_used_ore_state_in_full_chunk(self):
        payload = zlib.compress(b'ore_face surface_sample_')
        record = (len(payload) + 1).to_bytes(4, 'big') + b'\x02' + payload
        raw = b'\x00\x00\x01\x01' + bytes(4092) + record
        fake_save = {'fml': {'Registries': {'minecraft:block': {'ids': []}}},
                     'Data': {**{f'Spawn{axis}': 0 for axis in 'XYZ'}, 'WorldGenSettings': {'seed': 1}}}
        sample = {'Name': 'ore_deposits:surface_sample_tin_quartz'}
        ore = {'Name': 'ore_deposits:tin_quartz', 'Properties': {'ore_face': '0'}}
        section = {'Y': 0, 'block_states': {'palette': [sample, ore], 'data': [0] * 256}}
        chunk = {'Status': 'minecraft:full', 'xPos': 0, 'zPos': 0, 'sections': [section]}
        with patch.object(Path, 'glob', return_value=[Path('r.0.0.mca')]), \
                patch.object(Path, 'read_bytes', return_value=raw), patch.object(Path, 'exists', return_value=False), \
                patch.object(bodies.nbtlib, 'load', return_value=fake_save), \
                patch.object(bodies.nbtlib.File, 'parse', return_value=chunk):
            self.assertEqual(0, bodies.inspect(Path('fixture'))['full_chunks_with_ore'])
            section['block_states']['data'][0] = 1
            self.assertEqual(1, bodies.inspect(Path('fixture'))['full_chunks_with_ore'])

    def test_cache_reencodes_matching_pixels_with_noncanonical_png_metadata(self):
        import ore_body_art as art
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / 'synthetic.png'
            image = Image.new('RGBA', (16, 16), (20, 40, 60, 255))
            info = PngImagePlugin.PngInfo()
            info.add_text('stale', 'metadata')
            image.save(path, pnginfo=info)
            art.emit(path, True, image=image)
            first = path.read_bytes()
            self.assertNotIn(b'stale', first)
            art.emit(path, True, image=image)
            self.assertEqual(first, path.read_bytes())

    def test_signal_races_do_not_misreport_clean_stops(self):
        child = Mock(pid=42)
        child.poll.return_value = None
        child.wait.return_value = 0
        with patch.object(exposure.os, 'killpg', side_effect=[None, ProcessLookupError]):
            self.assertTrue(exposure.stop(child, graceful=True))
        child.wait.assert_called_once_with(timeout=90)
        child.wait.side_effect = [subprocess.TimeoutExpired('child', 90), subprocess.TimeoutExpired('child', 15), 0]
        with patch.object(exposure.os, 'killpg', side_effect=ProcessLookupError) as kill:
            self.assertFalse(exposure.stop(child, graceful=True))
        self.assertEqual([signal.SIGTERM, signal.SIGKILL, 0], [call.args[1] for call in kill.call_args_list])

    def test_reviewed_processing_payouts_match_guaranteed_counts(self):
        data = Path(__file__).resolve().parents[1] / 'src/main/resources/data/ore_deposits'
        from generate_phase3_resources import canonical_output
        for path in sorted((data / 'processing_definitions').glob('*.json')):
            routes = json.loads(path.read_text())['routes']
            payouts = json.loads((data / 'recipes/compat/pneumaticcraft/separation' / path.name).read_text())['results']
            for entry in routes['tech']['coproducts']:
                payout = canonical_output(entry['material'])
                self.assertEqual(payout['count'], entry['guaranteed_count'])
                self.assertIn(payout, payouts)
            if path.stem == 'black_shale':
                self.assertNotIn('trace', routes['waterlogged_zinc']['grades'])


if __name__ == '__main__':
    unittest.main()
