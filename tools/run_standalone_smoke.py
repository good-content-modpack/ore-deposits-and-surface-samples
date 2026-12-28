#!/usr/bin/env python3
"""Bounded native dedicated-server startup without EV, DAG, Unearthed or the probe mod.
Prepare with ./gradlew prepareExposureLaunch. This is not a renderer or full-pack test.
"""
import errno
import fcntl
import json
import os
from pathlib import Path
import re
import subprocess
import time
import uuid
from exposure_diagnostics import fixture_server_properties
from run_exposure_probe import stop

ROOT = Path(__file__).resolve().parents[1]
RUN = ROOT / 'run-exposure/standalone-server'


def acquire_lock(lock, timeout=60):
    deadline = time.monotonic() + timeout
    while True:
        try:
            fcntl.lockf(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            return
        except OSError as error:
            if error.errno not in (errno.EACCES, errno.EAGAIN):
                raise
            if time.monotonic() >= deadline:
                raise RuntimeError('Timed out waiting for standalone fixture Forge cache lock') from error
            time.sleep(.2)


def validate_fixture(run):
    settings = fixture_server_properties(run / 'server.properties')
    if (settings.get('server-ip') != '127.0.0.1' or settings.get('online-mode') != 'false'
            or settings.get('level-name', 'world') != 'world'):
        raise RuntimeError('Standalone fixture requires loopback-only offline mode and level-name=world')
    mods = run / 'mods'
    if mods.is_symlink() or (mods.exists() and not mods.is_dir()):
        raise RuntimeError('Unsafe standalone mods directory')
    if not mods.exists():
        return
    def unreadable(error):
        raise RuntimeError('Could not inspect standalone mods directory') from error
    for folder, dirs, files in os.walk(mods, onerror=unreadable):
        if any((Path(folder) / name).is_symlink() for name in dirs + files):
            raise RuntimeError('Symlink in standalone mods directory')
        if any(name.lower().endswith('.jar') for name in files):
            raise RuntimeError('Undeclared standalone mod JAR')


def main():
    launch = json.loads((ROOT / 'build/exposure-launch/standaloneserver.json').read_text())
    command = launch['command']
    for excluded in ('excavated-variants', 'dynamic-asset-generator', 'unearthed-', 'hyle-'):
        if any(excluded in argument for argument in command):
            raise RuntimeError(f'standalone launch contains {excluded}')
    if 'exposure_probe' in launch['environment'].get('MOD_CLASSES', ''):
        raise RuntimeError('standalone launch contains the companion probe')
    lock_path = Path.home() / '.worklane/forge-cache.lock'
    lock_path.parent.mkdir(parents=True, exist_ok=True)
    with lock_path.open('a') as lock:
        acquire_lock(lock)
        run_fixture(command, launch['environment'])


def run_fixture(command, environment):
    if RUN.resolve() != RUN.absolute():
        raise RuntimeError(f'Unsafe standalone fixture directory: {RUN}')
    RUN.mkdir(parents=True, exist_ok=True)
    properties = RUN / 'server.properties'
    if properties.is_symlink():
        raise RuntimeError('Unsafe standalone server.properties')
    if not properties.exists():
        properties.write_text('online-mode=false\nserver-ip=127.0.0.1\nserver-port=25586\n'
                              'view-distance=4\nsimulation-distance=4\nlevel-seed=831274\n'
                              'level-type=minecraft:flat\ngenerator-settings={"layers":'
                              '[{"block":"minecraft:bedrock","height":1},'
                              '{"block":"minecraft:stone","height":3}],"biome":"minecraft:plains"}\n')
    validate_fixture(RUN)
    eula = RUN / 'eula.txt'
    if eula.is_symlink():
        raise RuntimeError('Unsafe standalone eula.txt')
    eula.write_text('eula=true\n')
    attempts = RUN / 'attempts'
    if attempts.is_symlink():
        raise RuntimeError('Unsafe standalone attempts directory')
    attempt = attempts / uuid.uuid4().hex
    attempt.mkdir(parents=True, exist_ok=False)
    log = attempt / 'native.log'
    process = None
    ready = False
    try:
        with log.open('x') as output:
            process = subprocess.Popen(command, cwd=RUN, env=dict(os.environ, **environment),
                                       stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT,
                                       text=True, start_new_session=True)
        deadline = time.monotonic() + 600
        while time.monotonic() < deadline:
            text = log.read_text(errors='replace')
            if re.search(r'Done \([0-9.]+s\)! For help, type', text):
                ready = True
                process.stdin.write('list\n')
                process.stdin.flush()
                time.sleep(2)
                break
            if process.poll() is not None:
                raise RuntimeError(f'standalone server exited {process.returncode} before readiness')
            time.sleep(.5)
        if not ready:
            raise RuntimeError('standalone server readiness expired')
    finally:
        clean = stop(process, graceful=True)
    text = log.read_text(errors='replace')
    if not clean or process.returncode != 0 or re.search(r'/(?:ERROR|FATAL)\]|Exception in thread|Encountered an unexpected exception', text):
        raise RuntimeError(f'standalone startup/shutdown failed; inspect {log}')
    result = {'schema': 'better_ore_exposure_probe.standalone.v1', 'functional_status': 'pass',
              'native_server_ready': ready, 'optional_dependencies_absent': True,
              'process_cleanup_complete': True, 'diagnostics': 'audit separately', 'log': str(log)}
    with (attempt / 'result.json').open('x') as stream:
        json.dump(result, stream, indent=2)
        stream.write('\n')
    print(json.dumps(result), flush=True)


if __name__ == '__main__':
    main()
