import errno
import json
import tempfile
from pathlib import Path
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

import run_standalone_smoke as smoke


class StandaloneSmokeUnitTest(unittest.TestCase):
    def test_fresh_home_lock_parent_is_created_before_mock_launch(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            recipe = root / 'build/exposure-launch/standaloneserver.json'
            recipe.parent.mkdir(parents=True)
            recipe.write_text(json.dumps({'command': ['mock'], 'environment': {}}))
            home = root / 'home'
            home.mkdir()
            lock = home / '.worklane/forge-cache.lock'
            with patch.object(smoke, 'ROOT', root), patch.object(Path, 'home', return_value=home), \
                    patch.object(smoke, 'acquire_lock') as acquire, patch.object(smoke, 'run_fixture') as launch:
                smoke.main()
            self.assertTrue(lock.is_file())
            acquire.assert_called_once()
            launch.assert_called_once_with(['mock'], {})

    def test_validates_reused_loopback_configuration_and_absence_of_mod_jars(self):
        with tempfile.TemporaryDirectory() as directory:
            run = Path(directory)
            props = run / 'server.properties'
            props.write_text('online-mode=false\nserver-ip=\n')
            with self.assertRaisesRegex(RuntimeError, 'loopback'):
                smoke.validate_fixture(run)
            props.write_text('online-mode=false\nserver-ip=127.0.0.1\n')
            smoke.validate_fixture(run)
            (run / 'mods/1.20.1').mkdir(parents=True)
            (run / 'mods/1.20.1/provider.jar').write_bytes(b'fixture marker')
            with self.assertRaisesRegex(RuntimeError, 'Undeclared'):
                smoke.validate_fixture(run)

    def test_busy_lock_stops_at_its_own_deadline(self):
        with patch.object(smoke.fcntl, 'lockf', side_effect=BlockingIOError(errno.EAGAIN, 'busy')) as lock, \
             patch.object(smoke.time, 'monotonic', side_effect=[10, 10, 11]), \
             patch.object(smoke.time, 'sleep'):
            with self.assertRaisesRegex(RuntimeError, 'Forge cache lock'):
                smoke.acquire_lock(object(), timeout=1)
        self.assertEqual(2, lock.call_count)
        self.assertTrue(all(call.args[1] & smoke.fcntl.LOCK_NB for call in lock.call_args_list))

    def test_failed_rerun_leaves_preceding_receipt_and_log_as_a_distinct_attempt(self):
        with tempfile.TemporaryDirectory() as directory:
            run = Path(directory)
            process = SimpleNamespace(stdin=Mock(), poll=lambda: None, returncode=0)

            def launch(*args, stdout, **kwargs):
                stdout.write('Done (2.0s)! For help, type\n')
                return process

            with patch.object(smoke, 'RUN', run), patch.object(smoke.subprocess, 'Popen', side_effect=launch), \
                 patch.object(smoke.time, 'sleep'), patch.object(smoke, 'stop', side_effect=[True, False]), \
                 patch('builtins.print'):
                smoke.run_fixture(['mock'], {})
                prior_result, = list((run / 'attempts').glob('*/result.json'))
                prior_log = prior_result.with_name('native.log')
                evidence = prior_result.read_bytes(), prior_log.read_bytes()
                with self.assertRaisesRegex(RuntimeError, 'shutdown failed'):
                    smoke.run_fixture(['mock'], {})
            self.assertEqual([prior_result], list((run / 'attempts').glob('*/result.json')))
            self.assertEqual(2, len(list((run / 'attempts').glob('*/native.log'))))
            self.assertEqual(evidence, (prior_result.read_bytes(), prior_log.read_bytes()))


if __name__ == '__main__':
    unittest.main()
