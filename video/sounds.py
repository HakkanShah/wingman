"""The sounds of the app, in three styles. Usage: sounds.py [folder]. Needs ffmpeg and numpy.

Without a folder they go where the app takes them from: app/src/main/res/raw.
Only clean tones and no noise: hiss and clicks sound cheap on a phone's speaker. The notes lie between 500 and
1600 Hz, because lower ones are lost on it and higher ones are sharp. All of them belong to one chord.
"""
import pathlib, subprocess, sys
import numpy as np
from instruments import SR, T, hz

OUT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parent.parent / 'app/src/main/res/raw'


def tone(m, d, partials, attack):
    """[partials] are (times the note, how loud, how fast it fades)."""
    t = T(d); x = sum(g * np.sin(2 * np.pi * hz(m) * k * t) * np.exp(-t * fade) for k, g, fade in partials)
    # A round start: a straight ramp would tick.
    return x * np.sin(np.pi / 2 * np.minimum(1, t / attack)) ** 2


soft = lambda m, d=.5: tone(m, d, [(1, 1, 9), (2, .16, 16), (3, .03, 26)], .012)
wood = lambda m, d=.35: tone(m, d, [(1, 1, 17), (3.93, .22, 55), (9.2, .04, 110)], .003)


def drop(m, d=.22, rise=9):
    """A drop of water: the note runs up while it fades."""
    t = T(d); f = hz(m) * 2 ** (rise / 12 * (1 - np.exp(-t * 22)))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 20) * np.sin(np.pi / 2 * np.minimum(1, t / .006)) ** 2


def sound(name, seconds, peak, *parts):
    """[parts] are (when, what, how loud). [peak] is out of 1 and stays low: these play beside a chat."""
    x = np.zeros(int(seconds * SR))
    for at, part, gain in parts:
        i = int(at * SR); n = min(len(part), len(x) - i); x[i:i + n] += part[:n] * gain
    # Whatever is cut short ends softly instead of with a crack.
    t = T(seconds); x *= np.minimum(1, (seconds - t) / (seconds / 3)); x *= peak / np.abs(x).max()
    OUT.mkdir(parents=True, exist_ok=True)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '3',
                    '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', str(OUT / f'{name}.ogg')], input=(x * 32767).astype('<i2').tobytes(), check=True)


# tick: the wheel passes a mode. chosen: a mode is picked. ready: a reply arrives. used: a reply is taken.
sound('soft_tick', .05, .07, (0, soft(79, .05), 1))
sound('soft_chosen', .40, .20, (0, soft(74), 1), (.012, soft(81), .35))
sound('soft_ready', .60, .22, (0, soft(74), .8), (.11, soft(81), 1))
sound('soft_used', .36, .18, (0, soft(81), .8), (.07, soft(86), .7))

sound('drop_tick', .05, .08, (0, drop(79, .05, 4), 1))
sound('drop_chosen', .22, .20, (0, drop(74), 1))
sound('drop_ready', .36, .22, (0, drop(72), .8), (.12, drop(79), 1))
sound('drop_used', .20, .18, (0, drop(76, rise=14), 1))

sound('wood_tick', .05, .08, (0, wood(86, .05), 1))
sound('wood_chosen', .30, .20, (0, wood(79), 1))
sound('wood_ready', .46, .22, (0, wood(79), .8), (.09, wood(83), .85), (.18, wood(86), 1))
sound('wood_used', .30, .18, (0, wood(83), .8), (.06, wood(91), .7))
