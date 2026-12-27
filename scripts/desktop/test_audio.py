"""Decode a silent, temporary WAV through the Linux package's libmpv, without a sound card."""
import ctypes as c
import locale
import sys
import tempfile
import wave
from pathlib import Path

locale.setlocale(locale.LC_NUMERIC, 'C')
mpv = c.CDLL(str(Path(sys.argv[1]).resolve() / "audio/libmpv.so.2"))
handle = c.c_void_p
string = c.c_char_p

class Event(c.Structure):
    _fields_ = [('id', c.c_int), ('error', c.c_int), ('reply', c.c_uint64), ('data', handle)]

def bind(name, result, *types):
    fn = getattr(mpv, 'mpv_' + name)
    fn.restype, fn.argtypes = result, types
    return fn

def check(code):
    if code < 0:
        raise RuntimeError(f"mpv error {code}")

instance = bind('create', handle)()
if not instance:
    raise RuntimeError("mpv_create failed")
try:
    option = bind('set_option_string', c.c_int, handle, string, string)
    for key, value in [(b'ao', b'null'), (b'video', b'no'), (b'config', b'no')]:
        check(option(instance, key, value))
    check(bind('initialize', c.c_int, handle)(instance))
    wait = bind('wait_event', c.POINTER(Event), handle, c.c_double)
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / 'Teste de áudio.wav'
        with wave.open(str(path), 'wb') as w:
            w.setparams((1, 2, 44100, 0, 'NONE', ''))
            w.writeframes(bytes(44100))
        command = bind('command', c.c_int, handle, c.POINTER(string))
        check(command(instance, (string * 3)(b'loadfile', bytes(path), None)))
        started = False
        for _ in range(100):
            event = wait(instance, 3).contents
            if event.id == 8:  # MPV_EVENT_FILE_LOADED
                started = True
            if event.id == 7:  # MPV_EVENT_END_FILE
                reason = c.cast(event.data, c.POINTER(c.c_int))[0]
                if not started or reason != 0:
                    raise RuntimeError(f"unexpected playback end {reason}")
                print("OK: WAV file loaded and played to EOF with null output")
                break
            if event.id == 0:
                raise TimeoutError("MPV stopped responding")
        else:
            raise RuntimeError("no end of playback")
finally:
    bind('terminate_destroy', None, handle)(instance)
