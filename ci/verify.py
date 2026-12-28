"""Check the release archive without launching Minecraft or requiring an account."""
import hashlib
import io
import json
import struct
import zipfile
from pathlib import Path

meta = json.loads(Path('res/fabric.mod.json').read_text())
archive = Path(f"Yuru-{meta['version']}-{meta['depends']['minecraft']}.jar")
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    assert json.loads(z.read('fabric.mod.json')) == meta
    assert meta['environment'] == 'client'
    assert not any(path.startswith(('net/minecraft/', 'com/mojang/', 'trial/', 'check/')) for path in z.namelist())
    for path in (meta['icon'], 'assets/yuru/ui.png', 'assets/yuru/word.png'):
        assert z.read(path).startswith(b'\x89PNG\r\n\x1a\n')
    assert len(z.read('assets/yuru/ui.txt')) > 0
    for name in meta['mixins']:
        mixins = json.loads(z.read(name))
        for entry in mixins['client']:
            z.getinfo(mixins['package'].replace('.', '/') + '/' + entry + '.class')
    for name in ('Y', 'Accounts', 'Ui', 'Jobs', 'Panel', 'Impact', 'Scene', 'Basics', 'Profiles', 'Commands', 'Options', 'Microsoft'):
        data = z.read(f'yuru/{name}.class')
        assert struct.unpack('>H', data[6:8])[0] == 61
    for name in ("YuruAddon", "YuruAddon$Registry", "YuruAddon$Client", "YuruAddon$Player", "YuruAddon$Alt", "YuruAddon$Control"):
        z.getinfo(f"yuru/api/{name}.class")
    z.getinfo("yuru/Addons.class")
    z.getinfo("yuru/Controls.class")
    assert b'net/minecraft/class_310' in z.read('yuru/Accounts.class')
    with zipfile.ZipFile(io.BytesIO(z.read(meta['jars'][0]['file']))) as bundled:
        assert json.loads(bundled.read('fabric.mod.json'))['version'] == '1.10.2'
        bundled.getinfo('baritone/api/BaritoneAPI.class')
checksum = hashlib.sha256(archive.read_bytes()).hexdigest()
Path('checksums.txt').write_text(f'{checksum}  {archive.name}\n')
print(archive, checksum)
