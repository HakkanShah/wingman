"""The four sounds of the app, cut from the ones in the film. Usage: sounds.py [folder]. Needs ffmpeg and numpy.

Without a folder they go where the app takes them from: app/src/main/res/raw.
"""
import pathlib, subprocess, sys
import numpy as np
from instruments import SR, T, click, kick, pluck, pop, whoosh

OUT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parent.parent / 'app/src/main/res/raw'


def sound(name, seconds, peak, *parts):
    """[parts] are (when, what, how loud), as in the film. [peak] is out of 1 and stays low: these play beside a chat."""
    x = np.zeros(int(seconds * SR))
    for at, part, gain in parts:
        i = int(at * SR); n = min(len(part), len(x) - i); x[i:i + n] += part[:n] * gain
    # Whatever is cut short ends softly instead of with a crack.
    t = T(seconds); x *= np.minimum(1, (seconds - t) / min(.06, seconds / 3)); x *= peak / np.abs(x).max()
    OUT.mkdir(parents=True, exist_ok=True)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '2',
                    '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', str(OUT / f'{name}.ogg')], input=(x * 32767).astype('<i2').tobytes(), check=True)


ring = lambda m: pluck(m, .28, 2.0) * np.exp(-T(.28) * 6)
# The click is held back from what it is in the film, or it would use up all the loudness there is.
tap = [(0, click(1500), .20), (0, pop(240, 420), .20)]
# The wheel turning, at 15.35 in the film.
sound('wheel_tick', .04, .14, (0, click(3000), .32))
# A mode opening out of the W, at 15.95: the tap, the rush and the thump, drawn together to fit a thumb.
# A phone's speaker cannot play a deep thump, so there is less of that and more of the rush.
sound('mode_chosen', .32, .26, *tap, (0, whoosh(.32), .60), (.03, kick(), .16))
# A reply arriving, at 16.25, with two notes of the chime that brings in the name.
sound('reply_ready', .35, .24, (0, pop(300, 620), .22), (.05, ring(76), .10), (.105, ring(81), .10))
# A reply going into the message box, at 12.0.
sound('reply_used', .19, .22, *tap, (.05, pop(620, 980), .22))
