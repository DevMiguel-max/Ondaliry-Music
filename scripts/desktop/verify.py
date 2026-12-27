"""Validate the Windows ZIP and Linux archive, including launchers and classpath order."""
from pathlib import Path
import hashlib
import io
import struct
import sys
import tarfile
import zipfile

folder=Path(sys.argv[1])
prefix='Ondaliry Music/'
def check_pe(data, gui=False):
    assert data[:2]==b'MZ'
    pe=struct.unpack_from('<I',data,60)[0]
    assert data[pe:pe+6]==b'PE\x00\x00\x64\x86'
    assert struct.unpack_from('<H',data,pe+24)[0]==0x20b
    if gui:
        assert struct.unpack_from('<H',data,pe+24+68)[0]==2
def cp(data):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        manifest=z.read('META-INF/MANIFEST.MF').decode().replace('\r\n ','')
        assert 'Main-Class: com.maxrave.simpmusic.MainKt' in manifest
        assert 'DesktopCheck.class' in z.namelist()
        return manifest.split('Class-Path: ')[1].strip().split()
with zipfile.ZipFile(folder/'Ondaliry-Windows-10-11-x64.zip') as win:
    assert win.testzip() is None
    for file in ('Ondaliry Music.exe','runtime/bin/javaw.exe','runtime/bin/server/jvm.dll','mpv/libmpv-2.dll'):
        check_pe(win.read(prefix+file),file.endswith('.exe'))
    assert b'mpv_client_api_version' in win.read(prefix+'mpv/libmpv-2.dll')
    files=cp(win.read(prefix+'app.jar'))
    assert len(files)==len(win.read(prefix+'dependencies.txt').splitlines())==len(set(files))
    jars={prefix+f:hashlib.sha256(win.read(prefix+f)).digest() for f in files}
    with zipfile.ZipFile(io.BytesIO(win.read(prefix+files[0]))) as entry:
        assert 'com/maxrave/simpmusic/MainKt.class' in entry.namelist()
    print('Windows: PE x64, GUI launcher, runtime, libmpv and ZIP OK')
with tarfile.open(folder/'Ondaliry-Linux-x64.tar.gz','r|gz') as archive:
    found=set()
    for item in archive:
        name=item.name.removeprefix(prefix)
        if name in ('ondaliry','runtime/bin/java','instalar-menu.sh'):
            assert item.mode & 0o111
            found.add(name)
        if name=='audio/libmpv.so.2':
            assert archive.extractfile(item).read(4)==b'\x7fELF'
            found.add(name)
        if name=='app.jar':
            assert cp(archive.extractfile(item).read())==files
            found.add(name)
        if item.name in jars:
            assert hashlib.sha256(archive.extractfile(item).read()).digest()==jars.pop(item.name)
    assert not jars and len(found)==5
    print('Linux: launchers, runtime, libmpv OK. Identical JAR files on both platforms:',len(files))
