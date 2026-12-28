import json
import os
from pathlib import Path
import signal
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from gallery_contract import (record_gallery_completion, require_completed_gallery, run_client_group,
                              validate_trials, wait_for_clean_stop)


class GalleryContractTest(unittest.TestCase):
    def test_boot_log_does_not_admit_an_unfinished_gallery_and_receipt_binds_locations(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as directory:
            fixture = Path(directory)
            (fixture / 'world').mkdir()  # Empty path fixture, never a save.
            (fixture / 'boot-1.log').write_text('synthetic boot starting')
            (fixture / 'locations.json').write_text('[]')
            with self.assertRaisesRegex(ValueError, 'stopped'):
                require_completed_gallery(fixture)
            record_gallery_completion(fixture)
            require_completed_gallery(fixture)
            with self.assertRaises(FileExistsError):
                record_gallery_completion(fixture)
            (fixture / 'locations.json').write_text('[0]')
            with self.assertRaisesRegex(ValueError, 'inconsistent'):
                require_completed_gallery(fixture)

    def test_stop_wait_cannot_be_optimized_away(self):
        from unittest.mock import Mock
        process = Mock()
        process.wait.return_value = 9
        with self.assertRaisesRegex(RuntimeError, 'boot 1.*exit 9'):
            wait_for_clean_stop(process, 1)
        process.wait.assert_called_once_with(timeout=90)

    def test_trial_duration_and_count_are_explicit(self):
        validate_trials(json.loads('{"ticks": 1200, "trials": ' + json.dumps([{}] * 16) + '}'))
        for result in (None, {'ticks': 1200.0, 'trials': [{}] * 16}, {'ticks': 1200, 'trials': [{}] * 15},
                       {'ticks': 1199, 'trials': [{}] * 16}, {'ticks': 1200, 'trials': 'x' * 16}):
            with self.subTest(result=result), self.assertRaises(ValueError):
                validate_trials(result)

    def test_timeout_terminates_group_then_reaps_wrapper_and_preserves_exception(self):
        cmd = ['mock-wrapper']
        failure = subprocess.TimeoutExpired(cmd, 180)
        calls = []
        with patch('gallery_contract.subprocess.Popen') as popen, patch('gallery_contract.time.sleep'), \
                patch('gallery_contract.os.killpg', side_effect=lambda pid, sig: calls.append((pid, sig))):
            proc = popen.return_value.__enter__.return_value
            proc.pid = 942

            def wait(timeout=None):
                calls.append(('wait', timeout))
                if timeout:
                    raise failure
                return 1

            proc.wait.side_effect = wait
            with self.assertRaises(subprocess.TimeoutExpired) as got:
                run_client_group(cmd, timeout=180, env=dict(os.environ))
            self.assertIs(failure, got.exception)
            self.assertIs(popen.call_args.kwargs['start_new_session'], True)
        self.assertEqual([('wait', 180), (942, signal.SIGTERM), (942, signal.SIGKILL), ('wait', None)], calls)


if __name__ == '__main__':
    unittest.main()
