"""Export a standalone Flatpak bundle from the Linux staging tree."""
from pathlib import Path
import shutil
import tempfile
import subprocess
import os
import sys
stage=Path(sys.argv[1]).resolve()
out=Path(sys.argv[2]).resolve()
app="com.ondaliry.music"
def link(src,dst):
    try:
        os.link(src,dst)
    except OSError:
        shutil.copy2(src,dst)
with tempfile.TemporaryDirectory(dir=stage.parent) as tmp:
    tmp=Path(tmp)
    build=tmp/'build'
    files=build/'files'
    (files/'bin').mkdir(parents=True)
    dest=files/'ondaliry'
    shutil.copytree(stage,dest,symlinks=True,copy_function=link)
    (files/'bin/ondaliry').symlink_to('../ondaliry/ondaliry')
    (build/'metadata').write_text(f"""[Application]
name={app}
runtime=org.freedesktop.Platform/x86_64/25.08
sdk=org.freedesktop.Sdk/x86_64/25.08
command=ondaliry

[Context]
shared=network;ipc;
sockets=x11;pulseaudio;
devices=dri;
filesystems=xdg-music:ro;
persistent=.simpmusic;.java;.skiko;

[Session Bus Policy]
org.kde.StatusNotifierWatcher=talk
org.freedesktop.Notifications=talk
org.mpris.MediaPlayer2.ondaliry=own
""")
    for path,source in [('applications/'+app+'.desktop',app+'.desktop'),('icons/hicolor/512x512/apps/'+app+'.png','icon.png')]:
        for root in [files,build/'export']:
            f=root/'share'/path
            f.parent.mkdir(parents=True,exist_ok=True)
            shutil.copyfile(stage/source,f)
    repo=tmp/'repo'
    subprocess.run(['flatpak','build-export',*(['--disable-sandbox'] if os.environ.get('LOCAL_ICON_CHECK')=='1' else []),'--arch=x86_64',repo,build,'stable'],check=True)
    subprocess.run(['flatpak','build-bundle','--arch=x86_64',repo,out,app,'stable'],check=True)
