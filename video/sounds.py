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


def voice(d, notes, wobble=0, rate=7, pulse=0, beat=0):
    """The W on Home. It has no words, only a small round voice that glides through [notes], (when, which note).
    [wobble] shakes the pitch by so many notes, [pulse] the loudness by so much of it."""
    t = T(d); at, m = zip(*notes)
    # Bent, not in straight lines, so that it is sung and not a siren.
    glide = np.interp(t, np.array(at) * d, m); k = np.hanning(int(.035 * SR)); k /= k.sum()
    glide = np.convolve(np.pad(glide, len(k), 'edge'), k, 'same')[len(k):-len(k)]
    p = 2 * np.pi * np.cumsum(440 * 2 ** ((glide + wobble * np.sin(2 * np.pi * rate * t) - 69) / 12)) / SR
    x = np.sin(p) + .22 * np.sin(2 * p) * np.exp(-t * 5) + .05 * np.sin(3 * p) * np.exp(-t * 9)
    return x * (1 - pulse * (.5 + .5 * np.cos(2 * np.pi * beat * t))) * np.sin(np.pi / 2 * np.minimum(1, t / .014)) ** 2 * np.sin(np.pi / 2 * np.minimum(1, (d - t) / (d * .45))) ** 2


# boop: poked. giggle: it plays. whirl: spun. purr: stroked. crouch: held. leap: let go. huff: had enough. dizzy: spun too much.
sound('w_boop', .20, .20, (0, voice(.17, [(0, 76), (.35, 83), (1, 79)]), 1))
sound('w_giggle', .52, .19, *[(i * .095, voice(.12, [(0, m), (.4, m + 4), (1, m + 1)]), g) for i, (m, g) in enumerate([(79, .8), (83, 1), (81, .85), (86, .9)])])
sound('w_whirl', .62, .15, (0, voice(.6, [(0, 72), (.3, 84), (1, 74)], .5, 17, .45, 17), 1))
sound('w_purr', .50, .13, (0, voice(.48, [(0, 73), (.5, 75), (1, 73)], .15, 5, .8, 25), 1))
sound('w_crouch', 1.15, .10, (0, voice(1.12, [(0, 71), (1, 83)], .25, 14, .4, 14), 1))
sound('w_leap', .46, .21, (0, voice(.30, [(0, 74), (.45, 88), (1, 86)]), 1), (.17, voice(.25, [(0, 86), (1, 91)]), .35))
sound('w_huff', .44, .18, (0, voice(.14, [(0, 76), (1, 73)]), .9), (.16, voice(.27, [(0, 75), (.3, 74), (1, 66)]), 1))
sound('w_dizzy', .95, .15, (0, voice(.92, [(0, 84), (1, 69)], 1.6, 5.5), 1))
sound('w_wake', .50, .19, (0, voice(.17, [(0, 72), (1, 79)]), .8), (.15, voice(.30, [(0, 79), (.4, 86), (1, 84)]), 1))
sound('w_sigh', .60, .14, (0, voice(.57, [(0, 77), (.25, 78), (1, 65)], .15, 5), 1))


def wee(d, notes):
    """The one word it has: "weeee". The same voice, but with a mouth: every overtone is as loud as the mouth lets it
    through, and the mouth goes from the round w to a wide e."""
    t = T(d); at, m = zip(*notes); glide = np.interp(t, np.array(at) * d, m); k = np.hanning(int(.07 * SR)); k /= k.sum()
    glide = np.convolve(np.pad(glide, len(k), 'edge'), k, 'same')[len(k):-len(k)]
    f = 440 * 2 ** ((glide + .35 * np.sin(2 * np.pi * 6.5 * t) * np.minimum(1, t / .4) - 69) / 12); w = 2 * np.pi * np.cumsum(f) / SR
    mouth = np.clip((t - .05) / .13, 0, 1); mouth = mouth * mouth * (3 - 2 * mouth); x = np.zeros(len(t))
    second, third = 750 + 1950 * mouth, 2300 + 1000 * mouth
    for n in range(1, 9):
        h = n * f; through = 1 / (1 + ((h - 420) / 260) ** 2) + (.25 + .3 * mouth) / (1 + ((h - second) / 330) ** 2) + .22 * mouth / (1 + ((h - third) / 380) ** 2)
        x += np.sin(n * w) * through * np.clip((5200 - h) / 1200, 0, 1)
    return x * (.35 + .65 * mouth) * np.sin(np.pi / 2 * np.minimum(1, t / .03)) ** 2 * np.sin(np.pi / 2 * np.minimum(1, (d - t) / (d * .4))) ** 2


# Swiped into a spin: up with joy, a while at the top, and down again as it slows.
sound('w_wee', 1.15, .20, (0, wee(1.12, [(0, 69), (.28, 79), (.55, 80), (1, 72)]), 1))

def opening():
    """The opening shot, 2.8 seconds, in stereo and in time with Opening.kt: they wind around each other and rise,
    strike at 1.35, and leave at 2.1. The deep part of the blow is for headphones, the chord above it for the phone."""
    LOCK, LEAVE = 1.35, 2.1; d = 3.3; t = T(d); left = np.zeros(len(t)); right = np.zeros(len(t))

    def put(at, x, gain, pan=0.):
        """[pan] from -1 to 1, one number or one for each moment."""
        i = int(at * SR); n = min(len(x), len(t) - i); p = (np.broadcast_to(pan, len(x))[:n] + 1) * np.pi / 4
        left[i:i + n] += x[:n] * gain * np.cos(p); right[i:i + n] += x[:n] * gain * np.sin(p)

    # Two voices circle each other as the two flyers do, faster towards the end, and climb to the strike.
    f = T(LOCK); p = f / LOCK; a = (1 - p) ** 1.5 * 9.5
    for side, low in ((0, 50), (np.pi, 57)):
        m = low + 19 * p ** 2.2 + .5 * np.sin(a + side)
        w = 2 * np.pi * np.cumsum(440 * 2 ** ((m - 69) / 12)) / SR
        near = .55 + .45 * np.sin(a + side)
        x = (np.sin(w) + .5 * np.sin(2.003 * w) + .28 * np.sin(3.99 * w) * p + .12 * np.sin(6.02 * w) * p) * p ** 1.6 * near * np.minimum(1, (LOCK - f) / .03)
        put(0, x, .34, .8 * np.cos(a + side))
    # The blow.
    b = T(.7); put(LOCK, np.sin(2 * np.pi * np.cumsum(46 + 120 * np.exp(-b * 26)) / SR) * np.exp(-b * 7) * np.minimum(1, b / .003), .85)
    k = T(.12); put(LOCK, np.sin(2 * np.pi * np.cumsum(300 + 1500 * np.exp(-k * 70)) / SR) * np.exp(-k * 38) * np.minimum(1, k / .002), .5)
    for i, (m, g) in enumerate([(62, .30), (69, .28), (74, .30), (78, .24), (81, .22), (86, .16)]):
        put(LOCK + .004 * i, tone(m, 1.6, [(1, 1, 2.6), (2, .3, 4.5), (3.01, .10, 7)], .006), g, (-1) ** i * .35)
    # Sparks, falling all around.
    r = np.random.default_rng(4)
    for i in range(16):
        put(LOCK + .05 + r.random() * .75, tone(r.choice([86, 90, 93, 98, 102]), .3, [(1, 1, 16), (2.01, .2, 30)], .002), .06 + .05 * r.random(), r.uniform(-.9, .9))
    # Up and away to Home, and down with a small bounce.
    put(LEAVE, voice(.6, [(0, 69), (.6, 83), (1, 86)], .4, 9), .16, np.linspace(-.2, .6, len(T(.6))))
    put(LEAVE + .62, voice(.2, [(0, 81), (.35, 88), (1, 86)]), .22, .5)
    # The same room for all of it.
    for ch in (left, right):
        for ms, g in ((37, .22), (61, .16), (97, .11), (151, .07)): n = int(ms * SR / 1000); ch[n:] += ch[:-n].copy() * g
    x = np.tanh(np.stack([left, right], 1) * 1.1); x *= np.minimum(1, (d - t) / .5)[:, None]; x *= .34 / np.abs(x).max()
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '2', '-i', '-', '-c:a', 'libvorbis', '-q:a', '4',
                    '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', str(OUT / 'w_opening.ogg')], input=(x * 32767).astype('<i2').tobytes(), check=True)


opening()
