"""Read-only 16 x 16 retouch accounting; no variant, mask or gallery outputs."""
import json
from pathlib import Path
import unittest
from PIL import Image

ART = Path(__file__).resolve().parents[1] / 'art/ore-material'


class RetouchCounts(unittest.TestCase):
    def test_actual_unchanged_non_host_texels_match_manifest(self):
        meta = json.loads((ART / 'review-05/manifest.json').read_text())
        for version, families in meta['variants'].items():
            for family, entry in families.items():
                name = f'{family}_solid.png'
                with self.subTest(version=version, family=family), \
                        Image.open(ART / 'review-04' / version / '16x16' / name) as before, \
                        Image.open(ART / 'review-05' / version / '16x16' / name) as after, \
                        Image.open(ART / 'review-04' / version / 'host-masks' / f'{family}.png') as mask:
                    rows = list(zip(before.convert('RGB').get_flattened_data(), after.convert('RGB').get_flattened_data(),
                                    mask.get_flattened_data(), strict=True))
                    self.assertEqual(51, sum(bool(host) for _, _, host in rows))
                    self.assertFalse(any(a != b and host for a, b, host in rows))
                    self.assertEqual(entry['core_original_texels'], sum(a == b and not host for a, b, host in rows))
                    if family == 'ironstone':
                        self.assertEqual(201, entry['core_original_texels'])
                    if family == 'coal_measures':
                        self.assertLess(entry['core_original_texels'], 205)


if __name__ == '__main__':
    unittest.main()
