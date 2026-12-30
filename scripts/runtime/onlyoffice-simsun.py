"""Run inside OnlyOffice Document Server 9.4.0-129 with licensed SimSun installed.

From int_qms in PowerShell:
  Get-Content -Raw scripts/runtime/onlyoffice-simsun.py | docker exec -i intruoyi-onlyoffice python3 - check
Use apply after container recreation, or restore to undo. Both restart the converter.
"""
import gzip
import hashlib
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path('/var/www/onlyoffice/documentserver')
CELL = ROOT / 'sdkjs/cell'
BACKUP = Path('/var/lib/onlyoffice/qms-simsun-7aa62')
ORIGINAL = '247131a6025698d8eddf60c744ca2f66bc14c28168a34089177ba8f2e18a7b43'
PATCHED = '2fa1fc6ed6ccb75e40ffe4067c715cd1de42f630c946f2a854a109a98852c27e'
FILES = ('sdk-all.js', 'sdk-all.js.gz', 'sdk-all.bin', 'sdk-all.bin.gz', 'sdk-all.cache')
OLD = b't.model.maxDigitWidth = t.maxDigitWidth = t.stringRender.getWidestCharWidth();'
NEW = rb"""var font = AscCommonExcel.g_oDefaultFormat.Font;
          var digitWidth = t.stringRender.getWidestCharWidth();
          // Windows GDI at 96 dpi measures SimSun 11 pt digits at 8 px.
          if (/^(SimSun|\u5b8b\u4f53)$/i.test(font.getName()) && font.getSize() === 11 && digitWidth === 7) {
              digitWidth = 8;
          }
          t.model.maxDigitWidth = t.maxDigitWidth = digitWidth;"""


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verify(folder, expected):
    if digest((folder / FILES[0]).read_bytes()) != expected:
        raise RuntimeError(f'Unexpected OnlyOffice engine in {folder}')
    with gzip.open(folder / FILES[1]) as source:
        if digest(source.read()) != expected:
            raise RuntimeError('Compressed engine differs from JavaScript')
    if not (folder / FILES[-1]).stat().st_size:
        raise RuntimeError('Empty spreadsheet cache')
    for name in FILES[2:4]:
        if (folder / name).exists() != (expected == ORIGINAL):
            raise RuntimeError(f'Unexpected binary state: {name}')


def activate(expected):
    verify(CELL, expected)
    subprocess.run(['documentserver-flush-cache.sh'], check=True)
    subprocess.run(['supervisorctl', 'restart', 'ds:converter'], check=True)
    served = subprocess.check_output(['curl', '-fsS', '--compressed',
                                      'http://localhost/sdkjs/cell/sdk-all.js'])
    if digest(served) != expected:
        raise RuntimeError('Served spreadsheet engine has the wrong hash')


def restore():
    verify(BACKUP, ORIGINAL)
    for name in FILES:
        shutil.copy2(BACKUP / name, CELL / name)
        shutil.chown(CELL / name, 'ds', 'ds')
    activate(ORIGINAL)


def main(action):
    js = CELL / FILES[0]
    data = js.read_bytes()
    current = digest(data)
    if current not in (ORIGINAL, PATCHED):
        raise RuntimeError('Unsupported OnlyOffice build. Review before updating.')
    if action == 'restore':
        restore()
        return
    for index in (ROOT / 'sdkjs/common/AllFonts.js', ROOT / 'server/FileConverter/bin/AllFonts.js'):
        if b'["SimSun",' not in index.read_bytes():
            raise RuntimeError(f'SimSun missing from {index}')
    if action == 'check' or current == PATCHED:
        verify(CELL, PATCHED)
        verify(BACKUP, ORIGINAL)
        print('SimSun adjustment active')
        return
    verify(CELL, ORIGINAL)
    patched = data.replace(OLD, NEW)
    if digest(patched) != PATCHED:
        raise RuntimeError('Unexpected patch result')
    if not BACKUP.exists():
        BACKUP.mkdir(mode=0o700)
        for name in FILES:
            shutil.copy2(CELL / name, BACKUP / name)
    verify(BACKUP, ORIGINAL)
    try:
        js.write_bytes(patched)
        (CELL / FILES[1]).write_bytes(gzip.compress(patched, mtime=0))
        # x2t prefers the packaged binary to the JS source.
        for name in FILES[2:]:
            (CELL / name).unlink()
        subprocess.run([ROOT / 'server/FileConverter/bin/x2t', '-create-js-cache'], check=True)
        shutil.chown(CELL / FILES[-1], 'ds', 'ds')
        activate(PATCHED)
    except Exception:
        restore()
        raise


if __name__ == '__main__':
    if sys.argv[1:] not in (['apply'], ['restore'], ['check']):
        sys.exit('Expected apply, restore or check')
    main(sys.argv[1])
