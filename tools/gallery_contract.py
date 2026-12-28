"""Receipt and mockable process boundaries shared by disposable gallery tools."""
import hashlib
import json
import os
import signal
import subprocess
import time


RECEIPT = 'gallery-complete.json'


def _locations_digest(root):
    locations = root / 'locations.json'
    if locations.is_symlink() or not locations.is_file():
        raise ValueError('Missing regular gallery locations file')
    return hashlib.sha256(locations.read_bytes()).hexdigest()


def wait_for_clean_stop(process, boot):
    status = process.wait(timeout=90)
    if status != 0:
        raise RuntimeError(f'Gallery boot {boot} failed to stop successfully (exit {status})')


def record_gallery_completion(root):
    payload = {'schema': 1, 'completed_boots': [0, 1], 'locations_sha256': _locations_digest(root)}
    with (root / RECEIPT).open('x') as stream:
        json.dump(payload, stream)


def require_completed_gallery(root):
    receipt = root / RECEIPT
    if receipt.is_symlink() or not receipt.is_file():
        raise ValueError('A fresh, successfully stopped two-boot gallery receipt is required')
    data = json.loads(receipt.read_text())
    world = root / 'world'
    if (type(data) is not dict or type(data.get('schema')) is not int or data['schema'] != 1
            or type(data.get('completed_boots')) is not list or any(type(n) is not int for n in data['completed_boots'])
            or data['completed_boots'] != [0, 1] or data.get('locations_sha256') != _locations_digest(root)
            or world.is_symlink() or not world.is_dir()):
        raise ValueError('Gallery completion, locations or world are missing or inconsistent')


def validate_trials(result):
    if (type(result) is not dict or type(result.get('ticks')) is not int or result['ticks'] != 1200
            or type(result.get('trials')) is not list or len(result['trials']) != 16):
        raise ValueError('Mining evidence must contain 16 trials at 1200 ticks')


def run_client_group(command, *, timeout, **options):
    with subprocess.Popen(command, start_new_session=True, **options) as process:
        try:
            code = process.wait(timeout=timeout)
        except (subprocess.TimeoutExpired, KeyboardInterrupt):
            try:
                os.killpg(process.pid, signal.SIGTERM)
            except ProcessLookupError:
                pass
            else:
                try:
                    # Keep the wrapper unreaped until the last signal: it may exit while
                    # the client or X server is still alive in the same group.
                    time.sleep(5)
                finally:
                    try:
                        os.killpg(process.pid, signal.SIGKILL)
                    except ProcessLookupError:
                        pass
            process.wait()
            raise
        if code != 0:
            raise subprocess.CalledProcessError(code, command)
