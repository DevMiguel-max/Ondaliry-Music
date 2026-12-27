"""Portable desktop packages. Run from Linux after :desktopApp:stagePortable."""
from pathlib import Path
from hashlib import sha256
import argparse
import os
import shutil
import subprocess
import tarfile
import tempfile
import urllib.request
import zipfile

SRC = Path(__file__).resolve().parent
ROOT = SRC.parents[1]
JAVA = "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jre_x64_{}_hotspot_21.0.13.1_2.{}"
MPV = "https://github.com/maxrave-dev/simpmusic-files/releases/download/abc/mpv-natives-{}-x64.tar.gz"
ASSETS = {
    "lin.tgz": (JAVA.format("linux","tar.gz"), "18f44fab9065217f3ba61d0eef8a7b5f3c3713aa7293001b0d4ac10ede3850f0"),
    "win.zip": (JAVA.format("windows","zip"), "e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1"),
    "windows-x64.tgz": (MPV.format("windows"), "256f17cf402c7583b8684d5a7cf585ad1b59695469219671f4887b9d8d272a99"),
    "linux-x64.tgz": (MPV.format("linux"), "26bbc41a94d9c4c5111504cdfecfeefd62b64c729d555d86744d0271de1af1bd"),
}

def asset(name):
    url, digest = ASSETS[name]
    f = cache / name
    if not f.exists():
        with urllib.request.urlopen(url,timeout=120) as source, tempfile.NamedTemporaryFile(dir=cache,delete=False) as tmp:
            shutil.copyfileobj(source, tmp)
        Path(tmp.name).replace(f)
    if sha256(f.read_bytes()).hexdigest() != digest:
        raise ValueError(f"SHA-256 mismatch: {name}")
    return f

def link(src, dst):
    try:
        os.link(src,dst)
    except OSError:
        shutil.copy2(src,dst)

def stage(folder):
    files=sorted((runtime/'lib').glob('*.jar'))
    if len(files)<2 or len(files)!=len((runtime/'dependencies.txt').read_text().splitlines()):
        raise ValueError("Rebuild :desktopApp:stagePortable first")
    (folder/'lib').mkdir(parents=True)
    for f in files:
        link(f, folder/'lib'/f.name)
    cp=" ".join('lib/'+f.name for f in files)
    manifest="Manifest-Version: 1.0\r\nMain-Class: com.maxrave.simpmusic.MainKt\r\nClass-Path: "+cp
    lines=manifest.splitlines()
    lines[-1:]=[lines[-1][i:i+68] if i==0 else " "+lines[-1][i:i+68] for i in range(0,len(lines[-1]),68)]
    subprocess.run(['javac','--release','21','-d',str(folder.parent),str(SRC/'DesktopCheck.java')],check=True)
    with zipfile.ZipFile(folder/'app.jar','w') as z:
        z.writestr('META-INF/MANIFEST.MF','\r\n'.join(lines)+'\r\n\r\n')
        z.write(folder.parent/'DesktopCheck.class','DesktopCheck.class')
    for src in [ROOT/'LICENSE',ROOT/'DESKTOP.md',runtime/'dependencies.txt',ROOT/'composeApp/src/commonMain/composeResources/files/aboutlibraries.json']:
        shutil.copyfile(src, folder/src.name)
    shutil.copyfile(ROOT/'branding/png/app-icon-512.png',folder/'icon.png')
    (folder/'components.txt').write_text("Ondaliry Music / SimpMusic © maxrave-dev and contributors, GPL-3.0\n"+
        "Temurin (OpenJDK 21), GPL-2.0 with Classpath Exception, see runtime/legal\n"+
        "MPV https://github.com/mpv-player/mpv and FFmpeg https://ffmpeg.org/\n"+
        "\n".join(f"{v[1]}  {v[0]}" for v in ASSETS.values())+"\n")

def linux(base):
    with tarfile.open(asset('lin.tgz')) as tf:
        tf.extractall(base.parent/'jdk',filter="data")
    next((base.parent/'jdk').iterdir()).rename(base/'runtime')
    with tarfile.open(asset('linux-x64.tgz')) as tf:
        tf.extractall(base.parent,filter="data")
    (base.parent/'linux-x64').rename(base/'audio')
    for name in ['ondaliry','instalar-menu.sh']:
        shutil.copyfile(SRC/name,base/name)
        (base/name).chmod(0o755)
    subprocess.run([str(base/'ondaliry'),'--check'],check=True)
    def normalize(info):
        info.uid=info.gid=0
        info.uname=info.gname='root'
        info.mode=0o755 if info.isdir() or info.mode & 0o111 else 0o644
        return info
    with tarfile.open(out/'Ondaliry-Linux-x64.tar.gz','w:gz',compresslevel=3) as tf:
        tf.add(base,arcname=base.name,filter=normalize)
    if args.keep_linux:
        base.rename(args.keep_linux)

def windows(base):
    subprocess.run(['sh',str(SRC/'build-exe.sh'),str(base.parent/'windows')],check=True)
    shutil.copyfile(base.parent/'windows/Ondaliry Music.exe',base/'Ondaliry Music.exe')
    (base/'Compatibilidade.cmd').write_bytes(b'@echo off\r\nsetlocal\r\nset ONDALIRY_SOFTWARE=1\r\n"%~dp0Ondaliry Music.exe"\r\n')
    (base/'Diagnostico.cmd').write_bytes(b'@echo off\r\ncd /d "%~dp0"\r\nruntime\\bin\\java.exe -cp app.jar DesktopCheck mpv\\libmpv-2.dll\r\npause\r\n')
    with zipfile.ZipFile(out/'Ondaliry-Windows-10-11-x64.zip','w',zipfile.ZIP_DEFLATED,compresslevel=5) as z:
        for f in sorted(base.rglob('*')):
            if f.is_file():
                z.write(f,f.relative_to(base.parent),compress_type=zipfile.ZIP_STORED if f.suffix=='.jar' else zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(asset('win.zip')) as jdk:
            for info in jdk.infolist():
                if not info.is_dir():
                    z.writestr(f"{base.name}/runtime/"+info.filename.split('/',1)[1],jdk.read(info))
        with tarfile.open(asset('windows-x64.tgz')) as tf:
            with tf.extractfile('windows-x64/libmpv-2.dll') as dll, z.open(base.name+'/mpv/libmpv-2.dll','w') as dest:
                shutil.copyfileobj(dll,dest)
    with zipfile.ZipFile(out/'Ondaliry-Windows-10-11-x64.zip') as z:
        if z.testzip(): raise ValueError("Invalid zip")
        for name in ('runtime/bin/javaw.exe','mpv/libmpv-2.dll','Ondaliry Music.exe'):
            with z.open(base.name+'/'+name) as f:
                if f.read(2)!=b'MZ':raise ValueError(name)

if __name__ == '__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--cache',type=Path,default=ROOT/'build/desktop-cache')
    parser.add_argument('--out',type=Path,default=ROOT/'build/desktop')
    parser.add_argument('--runtime',type=Path,default=ROOT/'desktopApp/build/portable')
    parser.add_argument('--keep-linux',type=Path)
    parser.add_argument('--target',choices=['linux','windows','both'],default='both')
    args=parser.parse_args()
    cache=args.cache.resolve()
    out=args.out.resolve()
    runtime=args.runtime.resolve()
    for path in [cache,out]:path.mkdir(exist_ok=True,parents=True)
    for target in [windows,linux]:
        if args.target in ['both',target.__name__]:
            with tempfile.TemporaryDirectory(dir=cache) as tmp:
                folder=Path(tmp)/'Ondaliry Music'
                stage(folder)
                target(folder)
