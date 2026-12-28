import io
import unittest
import zlib

from inspect_body_save import inspect_body, read_chunk, require_classification


class SaveInspectorUnitTest(unittest.TestCase):
    @staticmethod
    def record(compression=2):
        payload = zlib.compress(b'encoded NBT')
        header = b'\x00\x00\x02\x01'.ljust(8192, b'\0')
        return io.BytesIO(header + (len(payload) + 1).to_bytes(4, 'big') + bytes([compression]) + payload)

    def test_consumes_compression_before_decompression_and_verifies_full(self):
        def parse(data):
            self.assertEqual(data.read(), b'encoded NBT')
            return {'Status': 'minecraft:full', 'sections': []}

        self.assertEqual(read_chunk(self.record(), 0, 0, parse), {})
        with self.assertRaisesRegex(ValueError, 'unsupported compression'):
            read_chunk(self.record(1), 0, 0, parse)
        with self.assertRaisesRegex(ValueError, 'not FULL'):
            read_chunk(self.record(), 0, 0, lambda _: {'Status': 'not_full'})

    def test_slot_host_and_final_oracle_remain_enforced(self):
        bounds = (0, 0, 0, 0, 0, 0)
        family = 'tin_quartz'

        def chunk(name, slot):
            return lambda *_: {0: ([(name, slot)], 4, ())}

        native = chunk('ore_deposits:tin_quartz', 2)
        report = inspect_body(native, family, bounds)
        self.assertEqual(report['count'], 1)
        require_classification(report, allow_thin=True)
        with self.assertRaisesRegex(ValueError, 'requires an interior'):
            require_classification(report, allow_thin=False)
        with self.assertRaisesRegex(ValueError, 'Wrong host'):
            inspect_body(native, family, bounds, split=1)
        with self.assertRaisesRegex(ValueError, 'Unexpected ore_face'):
            inspect_body(chunk('ore_deposits:tin_quartz', 3), family, bounds)
        wrong = inspect_body(chunk('ore_deposits:core_tin_quartz', 0), family, bounds)
        with self.assertRaisesRegex(ValueError, 'classification errors'):
            require_classification(wrong, allow_thin=True)


if __name__ == '__main__':
    unittest.main()
