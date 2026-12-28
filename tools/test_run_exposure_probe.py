#!/usr/bin/env python3
"""Coordinator safety contracts; no Forge process and no player world."""
from concurrent.futures import ThreadPoolExecutor
import json
import subprocess
import tempfile
from threading import Barrier
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

from run_exposure_probe import finalize_round, fixture_path, reserve_run, stop, wall_launch_properties


class ExposureFixtureSafetyTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(dir=Path.home() / '.tmp')
        self.addCleanup(self.temp.cleanup)
        self.run_root = Path(self.temp.name) / 'new-run'

    def test_named_paths_reject_empty_or_reserved_names_and_never_overlap_unnamed(self):
        for fixture_id in ('', 'client', 'server', '../other'):
            with self.subTest(fixture_id=fixture_id), self.assertRaises(ValueError):
                fixture_path(self.run_root, 'tin_quartz', fixture_id)
        with self.assertRaises(ValueError):
            fixture_path(self.run_root, None, 'valid')
        unnamed = fixture_path(self.run_root, 'tin_quartz', None)
        named = fixture_path(self.run_root, 'tin_quartz', 'fresh')
        self.assertFalse(named.is_relative_to(unnamed))
        self.assertFalse(unnamed.is_relative_to(named))
        self.assertFalse(self.run_root.exists())

    def test_secondary_failures_do_not_replace_acceptance_failure_or_skip_other_logs(self):
        logs = [self.run_root / side / 'native-round-1.log' for side in ('server', 'client')]
        original = RuntimeError('client acceptance failed')
        with patch('run_exposure_probe.stop', side_effect=[OSError('cleanup failed'), True]) as stop_mock, \
             patch('run_exposure_probe.subprocess.run', side_effect=[Mock(returncode=1), Mock(returncode=0)]) as audits:
            finalize_round(object(), object(), logs, original)
        self.assertEqual(2, stop_mock.call_count)
        self.assertEqual(2, audits.call_count)
        self.assertEqual('client acceptance failed', str(original))
        self.assertTrue(any('cleanup failed' in note for note in original.__notes__))
        self.assertTrue(any('server/native-round-1.log' in note for note in original.__notes__))

    def test_retained_markerless_fixture_is_not_rewritten(self):
        world = self.run_root / 'server/world'
        world.mkdir(parents=True)
        retained = world / 'level.dat'
        retained.write_bytes(b'pre-existing save')
        with self.assertRaises(FileExistsError):
            reserve_run(self.run_root)
        for round_index in (0, 1):
            with self.assertRaises(RuntimeError):
                wall_launch_properties(world.parent, round_index)
        self.assertEqual(b'pre-existing save', retained.read_bytes())
        self.assertEqual({'world'}, {p.name for p in world.parent.iterdir()})
        self.assertEqual({'level.dat'}, {p.name for p in world.iterdir()})

    def test_wall_provision_is_exclusive_and_restart_requires_persisted_marker(self):
        reserve_run(self.run_root)
        cwd = self.run_root / 'server'
        world = cwd / 'world'
        (world / 'datapacks').mkdir(parents=True)
        mode, token = wall_launch_properties(cwd, 0)
        permit = cwd / 'exposure-probe-provision.json'
        self.assertTrue(mode.endswith('=provision'))
        authorization = json.loads(permit.read_text())
        self.assertEqual({'world': str(world), 'token': token.split('=', 1)[1]}, authorization)
        with self.assertRaises(FileExistsError):
            wall_launch_properties(cwd, 0)
        marker = world / 'exposure-probe-wall.json'
        marker.write_text('{}')
        with self.assertRaises(RuntimeError):
            wall_launch_properties(cwd, 1)
        permit.unlink()
        self.assertEqual(['-Dore_deposits.exposureProbe.wall=restart'], wall_launch_properties(cwd, 1))
        self.assertFalse(permit.exists())

    def test_concurrent_reservations_have_only_one_owner(self):
        together = Barrier(2)

        def contender():
            together.wait(timeout=5)
            try:
                reserve_run(self.run_root)
                return True
            except FileExistsError:
                return False

        with ThreadPoolExecutor(max_workers=2) as pool:
            outcomes = sorted(pool.map(lambda _: contender(), range(2)))
        self.assertEqual([False, True], outcomes)
        self.assertEqual([], list(self.run_root.iterdir()))

    def test_rejects_premature_exit_stop_delivery_failure_and_timeout(self):
        ended = Mock(pid=12345)
        ended.poll.return_value = 0
        broken_pipe = Mock(pid=12345)
        broken_pipe.poll.return_value = None
        broken_pipe.stdin.write.side_effect = BrokenPipeError()
        broken_pipe.wait.return_value = 0
        timeout = Mock(pid=12345)
        timeout.poll.return_value = None
        timeout.wait.side_effect = [subprocess.TimeoutExpired('synthetic-probe', 90), 0]
        def signal_group(pid, sig):
            if sig == 0:
                raise ProcessLookupError

        for process in (ended, broken_pipe, timeout):
            with self.subTest(process=process), patch('run_exposure_probe.os.killpg', side_effect=signal_group):
                self.assertFalse(stop(process, graceful=True))
        ended.stdin.write.assert_not_called()

    def test_nominal_exit_after_stop_is_required_for_restart(self):
        for result in (0, 1):
            process = Mock(pid=12345)
            process.poll.return_value = None
            process.wait.return_value = result
            with patch('run_exposure_probe.os.killpg', side_effect=ProcessLookupError):
                self.assertEqual(result == 0, stop(process, graceful=True))
            process.stdin.write.assert_called_once_with('stop\n')


if __name__ == '__main__':
    unittest.main()
