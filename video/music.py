"""The music and sounds of the video. 120 beats a minute, 44 seconds, F minor. Usage: music.py out.wav

Piano, strings, bells and the like are played by fluidsynth from the FluidR3 sound set (MIT licence). Drums, bass, synths and
effects are made here. Needs numpy, scipy, mido, pedalboard, fluidsynth and /usr/share/sounds/sf2/FluidR3_GM.sf2."""
import os, subprocess, sys, tempfile, wave
import mido
import numpy as np
from pedalboard import Chorus, Compressor, Delay, HighpassFilter, HighShelfFilter, LowpassFilter, LowShelfFilter, Pedalboard, PeakFilter, Reverb
from scipy.ndimage import maximum_filter1d, minimum_filter1d
from scipy.signal import butter, resample_poly, sosfilt

SR, LENGTH, BEAT, BAR = 48000, 44.0, .5, 2.0
N = int(SR * LENGTH)
FONT = os.environ.get('SOUNDFONT', '/usr/share/sounds/sf2/FluidR3_GM.sf2')
APP = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/res/raw')
rng = np.random.default_rng(7)
BUS = {k: np.zeros((N, 2)) for k in ('kick', 'drums', 'bass', 'chords', 'lead', 'air', 'fx', 'boom')}
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
T = lambda d: np.arange(int(SR * d)) / SR


def add(bus, at, x, gain=1.0, pan=0.0):
    i = int(round(at * SR)); b = BUS[bus]
    if i < 0: x, i = x[-i:], 0
    n = min(len(x), N - i)
    if n <= 0: return
    if x.ndim == 1:
        a = (pan + 1) * np.pi / 4; x = np.stack([x * np.cos(a), x * np.sin(a)], 1) * 1.414
    b[i:i + n] += x[:n] * gain


def band(x, lo=None, hi=None, order=2):
    if lo: x = sosfilt(butter(order, lo, 'high', fs=SR, output='sos'), x, axis=0)
    if hi: x = sosfilt(butter(order, min(hi, SR * .49), 'low', fs=SR, output='sos'), x, axis=0)
    return x


def sweep(x, cut):
    """A low pass whose edge moves: blocks with their own filter, laid over each other."""
    n, hop = len(x), 1024; out = np.zeros_like(x); win = np.hanning(2 * hop + 1)[:-1]
    if x.ndim == 2: win = win[:, None]
    for i in range(-hop, n, hop):
        a, b = max(i, 0), min(i + 2 * hop, n)
        if b - a < 8: continue
        f = np.fft.rfft(x[a:b] * win[a - i:b - i], 4 * hop, axis=0); w = np.fft.rfftfreq(4 * hop, 1 / SR); c = cut[min(max(i + hop, 0), n - 1)]
        g = 1 / np.sqrt(1 + (w / c) ** 6); y = np.fft.irfft(f * (g[:, None] if x.ndim == 2 else g), axis=0)[:min(4 * hop, n - a)]
        out[a:a + len(y)] += y
    return out


def fade(x, a=.004, r=.01):
    n, m = int(a * SR), int(r * SR); e = np.ones(len(x)); e[:n] = np.linspace(0, 1, n); e[-m:] *= np.linspace(1, 0, m)
    return x * (e[:, None] if x.ndim == 2 else e)


# ---- Made here
def saws(notes, d, voices=7, spread=.13):
    """Wide detuned saws, made at twice the rate so that they stay clean."""
    t = np.arange(int(2 * SR * d)) / (2 * SR); out = np.zeros((len(t), 2))
    for m in notes:
        for v in range(voices):
            f = hz(m + spread * (v - (voices - 1) / 2) / ((voices - 1) / 2 or 1)); p = (t * f + rng.random()) % 1; dt = f / (2 * SR); s = 2 * p - 1
            lo, hi = p < dt, p > 1 - dt; q = p[lo] / dt; s[lo] -= q + q - q * q - 1; q = (p[hi] - 1) / dt; s[hi] -= q * q + q + q + 1
            a = np.pi / 4 * (1 + .85 * ((v % 2) * 2 - 1) * (v / voices)); out[:, 0] += s * np.cos(a); out[:, 1] += s * np.sin(a)
    return resample_poly(out, 1, 2, axis=0) / (len(notes) * voices) ** .5 * .5


def kick(d=.42):
    t = T(d); f = 47 + 165 * np.exp(-t * 42) + 900 * np.exp(-t * 320); x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 7.5)
    return fade(np.tanh(x * 2.1) * .85 + band(rng.standard_normal(len(t)), 2500) * np.exp(-t * 420) * .22, .0005, .05)


def clap():
    t = T(.34); n = band(rng.standard_normal((len(t), 2)), 900, 9000); e = sum(np.where(t >= k, np.exp(-(t - k) * 210), 0) for k in (0, .011, .021)) * .6 + np.where(t >= .028, np.exp(-(t - .028) * 17), 0)
    body = np.sin(2 * np.pi * 195 * t) * np.exp(-t * 32) * .5
    return fade(n * e[:, None] * .5 + body[:, None] * .6)


def hat(d=.05, tone=8500):
    t = T(d * 4); x = sum(np.sign(np.sin(2 * np.pi * f * t + i)) for i, f in enumerate((3207, 4311, 5423, 6791, 7989))) / 5
    return fade(band(x * .5 + rng.standard_normal(len(t)) * .7, tone) * np.exp(-t / d), .0005)


def sub(m, d, grit=1.4, slide=0):
    t = T(d); f = hz(m) * 2 ** (slide / 12 * np.exp(-t * 26)); p = 2 * np.pi * np.cumsum(f) / SR
    x = np.tanh((np.sin(p) + .32 * np.sin(2 * p) + .10 * np.sin(3 * p)) * grit) * np.minimum(1, np.exp(-(t - d * .55) * 5))
    return fade(x, .004, .02)


def pluck(m, d=.5, bright=1.0):
    t = T(d); x = sum(np.sin(2 * np.pi * hz(m) * k * t + k) / k ** 1.15 * np.exp(-t * (5 + 3.2 * k / bright)) for k in range(1, 14) if hz(m) * k < 15000)
    return fade(x * .5, .002)


def noise_rise(d, lo=300, hi=14000, power=2.2):
    t = T(d); x = rng.standard_normal((len(t), 2)); return fade(sweep(x, lo * (hi / lo) ** (t / d)) * ((t / d) ** power)[:, None], .01, .004)


def whoosh(d=.6, peak=.6, top=6000):
    t = T(d) / d; e = np.where(t < peak, (t / peak) ** 2.5, ((1 - t) / (1 - peak)) ** 1.6); x = band(rng.standard_normal((len(t), 2)), 180)
    pan = np.stack([np.cos(t * np.pi / 2), np.sin(t * np.pi / 2)], 1); return sweep(x, 350 + top * e) * e[:, None] * pan


def impact(d=3.2):
    t = T(d); f = 34 + 70 * np.exp(-t * 9); low = np.tanh(np.sin(2 * np.pi * np.cumsum(f) / SR) * 2.4) * np.exp(-t * 1.9)
    air = band(rng.standard_normal((len(t), 2)), 250, 7000) * (np.exp(-t * 5) * .5 + np.exp(-t * 60))[:, None]
    ring = sum(np.sin(2 * np.pi * f0 * t + f0) * np.exp(-t * (1.5 + i * .6)) for i, f0 in enumerate((698.5, 1046.5, 1661, 2489, 3322))) * .03
    return fade(low[:, None] * .9 + air * .35 + ring[:, None], .001, .3)


def key(level=1):
    t = T(.05); return fade((band(rng.standard_normal(len(t)), 1300, 6500) * np.exp(-t * 190) + np.sin(2 * np.pi * (190 + 60 * rng.random()) * t) * np.exp(-t * 90) * .5) * level, .0005)


def pop(f0, f1, d=.17):
    t = T(d); f = f0 + (f1 - f0) * (1 - np.exp(-t * 38)); return fade(np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 21), .002)


def app(name):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', f'{APP}/{name}.ogg', '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).reshape(-1, 2).astype(float)


# ---- Played by real instruments
def play(program, notes, bus, gain=1.0, fx=None, bank=0):
    """notes: (at, midi note, length, how hard 0..1)."""
    mid = mido.MidiFile(ticks_per_beat=960); tr = mido.MidiTrack(); mid.tracks.append(tr); tick = lambda s: int(round(s / BEAT * 960))
    ev = [(0, mido.MetaMessage('set_tempo', tempo=500000)), (0, mido.Message('program_change', program=program))]
    for at, m, d, v in notes: ev += [(tick(at), mido.Message('note_on', note=m, velocity=int(np.clip(v * 127, 1, 127)))), (tick(at + d), mido.Message('note_off', note=m))]
    now = 0
    for at, m in sorted(ev, key=lambda e: (e[0], e[1].type == 'note_on')): m.time = at - now; now = at; tr.append(m)
    with tempfile.TemporaryDirectory() as tmp:
        mid.save(f'{tmp}/a.mid'); subprocess.run(['fluidsynth', '-ni', '-R', '0', '-C', '0', '-g', '.8', '-r', str(SR), '-O', 's16', '-F', f'{tmp}/a.wav', FONT, f'{tmp}/a.mid'], check=True, capture_output=True)
        with wave.open(f'{tmp}/a.wav') as w: x = np.frombuffer(w.readframes(w.getnframes()), np.int16).reshape(-1, 2) / 32768
    if fx: x = run(x, *fx)
    add(bus, 0, x, gain)


def run(x, *effects): return Pedalboard(list(effects))(x.astype(np.float32).T, SR).T.astype(float)


PIANO, RHODES, MARIMBA, GLOCK, NYLON, CLAV, PIZZ, STRINGS, CHOIR, BRASS, WARM = 0, 4, 12, 9, 24, 7, 45, 48, 52, 61, 89
# Chords as they lie under the hand, and their bass.
FM, DB, AB, EB = ([56, 60, 63, 67], 41), ([56, 60, 63, 65], 37), ([55, 60, 63, 68], 44), ([55, 58, 63, 65], 39)
SONG = {8: FM, 10: DB, 12: AB, 14: EB, 16: FM, 18: DB, 20: FM, 22: DB, 24: AB, 26: EB, 28: DB, 30: EB, 32: FM, 34: DB, 36: DB, 38: EB, 40: FM, 42: AB}
HOOK = {id(FM): [72, 75, 77, 80, 79, 75], id(DB): [72, 75, 77, 80, 82, 80], id(AB): [72, 75, 79, 80, 79, 75], id(EB): [70, 75, 77, 79, 77, 75]}
STEPS = [0, 3, 6, 10, 12, 14]; S16 = BEAT / 4; swing = lambda k: k * S16 + (.014 if k % 2 else 0)
kicks = []


def drum_bar(at, clap_on=True, hats=1.0, kick_on=(0, 4, 8, 12), fill=False):
    for k in kick_on: kicks.append(at + swing(k)); add('kick', at + swing(k), kick(), .80)
    if clap_on:
        for k in (4, 12): add('drums', at + swing(k), clap(), .46)
        add('drums', at + swing(15), clap(), .09, -.3)
    for k in range(16):
        v = (.085 if k % 4 == 2 else .042 if k % 2 == 0 else .030) * hats * (.85 + .3 * rng.random())
        if k % 4 == 2: add('drums', at + swing(k), hat(.085, 7000), v * 1.3, .15)
        else: add('drums', at + swing(k), hat(.022), v, -.25 if k % 2 else .3)
    if fill:
        for i, k in enumerate((10, 11, 13, 14, 15)): add('drums', at + swing(k), clap(), .10 + .05 * i, -.4 + .2 * i)


def bass_bar(at, root, pattern=((0, 2.6, 0), (3, 1.6, 0), (6, 1.7, 12), (8, 1.5, 0), (11, 1.8, 0), (14, 1.6, 7))):
    for k, d, up in pattern: add('bass', at + swing(k), sub(root + (up if up != 7 else 7) - (12 if root > 42 else 0), d * S16, slide=5 if k == 0 else 0), .40)


def stab_bar(at, notes, cut=2600, hits=(0, 3, 6, 11, 14), gain=.30):
    for k in hits:
        x = saws(notes + [notes[0] + 12], .34); t = T(.34)[:len(x)]; add('chords', at + swing(k), fade(sweep(x, 260 + cut * np.exp(-t * 11)) * np.exp(-t * 6)[:, None], .003, .03), gain)


def hook_bar(at, chord, gain=.15, bright=1.0, up=0):
    for i, (k, m) in enumerate(zip(STEPS, HOOK[id(chord)])): add('lead', at + swing(k), pluck(m + up, .6, bright), gain * (1 if i % 2 == 0 else .82), .35 * (-1) ** i)


# ==== 0 to 8: you, a message, and no idea what to say
t = T(8.0); drone = sum(np.sin(2 * np.pi * hz(m) * t + i) * a for i, (m, a) in enumerate(((29, .5), (41, .28), (48, .10))))
add('boom', 0, fade(drone * np.minimum(1, t / 2.5) * (.82 + .18 * np.sin(2 * np.pi * t / 4)) * np.where(t > 7.6, np.maximum(0, (7.75 - t) / .15), 1), .05, .05), .16)
HALL = (Reverb(room_size=.86, damping=.35, wet_level=.42, dry_level=.62, width=1),)
play(PIANO, [(.5, 72, 1.4, .56), (1.0, 68, 1.2, .40), (1.5, 67, 1.6, .44), (2.0, 41, 2, .42), (2.0, 60, 2, .36), (2.5, 72, 1.4, .54), (3.0, 75, 1.0, .46), (3.5, 67, 1.4, .42),
             (4.0, 37, 2, .46), (4.0, 60, 2, .40), (4.0, 65, 2, .36), (4.5, 72, 1.2, .60), (5.0, 77, 1.0, .56), (5.5, 75, 1.2, .54), (6.0, 39, 1.7, .52), (6.0, 58, 1.6, .46), (6.0, 79, 1.5, .62), (6.5, 80, 1.1, .64)], 'air', .62, HALL)
play(STRINGS, [(2, 53, 2.1, .30), (2, 60, 2.1, .30), (4, 49, 2.1, .42), (4, 56, 2.1, .42), (4, 65, 2.1, .40), (6, 51, 1.7, .62), (6, 58, 1.7, .62), (6, 67, 1.7, .66), (6, 70, 1.7, .64)], 'air', .34, HALL)
for k in (2, 3, 4, 5, 6, 6.5, 7, 7.25): add('boom', k, kick(.6), .22 + .03 * (k - 2)); add('boom', k + .16, kick(.5), .11 + .02 * (k - 2))
add('fx', .5, pop(330, 620, .25), .26); add('fx', .5, whoosh(.5, .15, 2500), .10)
# He types, and deletes. The same moments as in scene.js.
for at, word, gone in ((1.75, 'yeah sure', 2.75), (3.25, 'haha ok', 4.0), (4.5, 'sounds good?', 5.75)):
    for i in range(len(word)): add('fx', at + i * .065, key(), .26 + .08 * rng.random(), .1)
    for i in range(len(word)): add('fx', gone + i * .03, key(.7), .20, -.12)
for i, at in enumerate((3.0, 4.0, 4.5, 5.0, 5.25, 5.5, 5.75, 6.0, 6.125, 6.25, 6.375, 6.5)): add('fx', at, pop(380 + 34 * i, 700 + 55 * i), .11 + .008 * i, (-1) ** i * .6)
add('fx', 5.75, noise_rise(2.0, 220, 13000), .20)
x = saws([53, 60, 65], 2.0); tt = np.arange(len(x)) / len(x); add('fx', 5.75, sweep(x, 200 * 40 ** tt) * (tt ** 2)[:, None], .30)
for i in range(16): add('drums', 6.75 + i * .0625, clap(), .02 + .016 * i, .3 * (-1) ** i)

# ==== 8: they strike. 8 to 20: the W, then the phone
def strike(at, gain=.9): add('fx', at, impact(), .62 * gain); add('fx', at, whoosh(1.4, .04, 9000), .16 * gain)
strike(8)
for i, (at, chord) in enumerate([(k, SONG[k]) for k in range(8, 20, 2)]):
    drum_bar(at, hats=.0 if i == 0 else 1, fill=i in (3,), kick_on=(0, 4, 8, 12) if i < 5 else (0, 4, 8)); bass_bar(at, chord[1]); stab_bar(at, chord[0], 2000 + 350 * i)
    if i: hook_bar(at, chord, .135 + .008 * i)
    if i >= 4: hook_bar(at, chord, .05, 1.6, 12)
SPACE = (Chorus(rate_hz=.6, depth=.2, mix=.35), Reverb(room_size=.7, wet_level=.28, dry_level=.7))
play(CHOIR, [(at + d, m + 12, .22, .72) for at in (8, 10, 12, 14, 16, 18) for d in (0, .375, 1.25) for m in SONG[at][0][1:]], 'lead', .24, SPACE)
play(WARM, [(at, m, 1.95, .5) for at in range(8, 20, 2) for m in SONG[at][0]], 'chords', .20, (HighpassFilter(220),))
# The phone rises, taps, swipes, send. As in scene.js.
add('fx', 11.5, whoosh(1.0, .55, 7000), .34)
add('fx', 13, app('soft_ready'), .5); add('fx', 13.75, app('soft_ready'), .30)
for at in (15, 16): add('fx', at - .12, whoosh(.35, .4, 5000), .16); add('fx', at, app('soft_tick'), .6)
add('fx', 17, app('soft_chosen'), .7); add('fx', 18, app('soft_used'), .7); add('fx', 18.02, whoosh(.8, .3, 9000), .30, .4); add('fx', 19, pop(420, 760), .16)
add('fx', 19, noise_rise(1.0, 500, 12000), .16)

# ==== 20 to 28: nine ways to say it, and each one is another instrument
TONES = [(20, RHODES), (22, PIZZ), (23, MARIMBA), (24, CLAV), (25, None), (26, NYLON), (26.5, STRINGS), (27, BRASS), (27.5, PIANO)]
ENDS = [a for a, _ in TONES[1:]] + [28]
strike(20, .55)
for (at, inst), end in zip(TONES, ENDS):
    chord = SONG[int(at // 2) * 2]; notes = HOOK[id(chord)]; n = int(round((end - at) / S16))
    add('fx', at - .1, whoosh(.34, .35, 8000), .22, -.3); add('fx', at, app('soft_tick'), .45)
    if inst is None:  # Savage: the bass bites
        for k, d, up in ((0, 2.4, 0), (3, 1.4, 12), (5, 1.4, 10), (6, 1.8, 7)): add('bass', at + swing(k), band(sub(chord[1] - (12 if chord[1] > 42 else 0) + up, d * S16, 9, 7), hi=2600), .34)
        for k in (0, 2, 3, 6): add('chords', at + swing(k), fade(saws([44, 51, 56], .16), .002, .05), .34)
        continue
    line = {RHODES: [(k, m - 12) for k, m in zip(STEPS, notes)] + [(k, m) for k in (0, 6) for m in chord[0]], PIZZ: [(0, notes[0]), (2, notes[2]), (3, notes[3]), (6, notes[1])], MARIMBA: [(0, 72), (1, 75), (2, 80), (3, 75), (4, 84), (6, 82), (7, 80)],
            CLAV: [(0, 56), (1, 63), (3, 68), (4, 67), (6, 63), (7, 68)], NYLON: [(0, 70), (1, 75), (2, 79), (3, 82)], STRINGS: [(0, 58), (0, 67), (0, 75), (0, 82)], BRASS: [(0, 51), (0, 58), (0, 63), (0, 67), (3, 63), (3, 70)], PIANO: [(0, 55), (0, 63), (0, 70), (0, 79), (2, 82), (3, 87)]}[inst]
    long = inst in (STRINGS,); gain = {STRINGS: .75, BRASS: .50, PIZZ: .42, CLAV: .30, MARIMBA: .50, NYLON: .62, RHODES: .24, PIANO: .50}[inst]
    play(inst, [(at + j * BAR + swing(k), m, .46 if long else .2 if inst != RHODES else .5, .86) for j in range(2 if inst == RHODES and n > 16 else 1) for k, m in line if k < n], 'lead', gain, (Reverb(room_size=.35, wet_level=.16, dry_level=.85),))
for i, at in enumerate((20, 22, 24, 26)):
    chord = SONG[at]; drum_bar(at, hats=.8, kick_on=(0, 4, 8, 12) if i < 3 else (0, 4, 8, 12, 14), fill=i == 3); play(WARM, [(at, m, 1.95, .45) for m in chord[0]], 'chords', .16, (HighpassFilter(220),))
    bass_bar(at, chord[1], ((0, 2.6, 0), (3, 1.6, 0), (6, 1.7, 12)) + (((8, 1.5, 0), (11, 1.8, 0), (14, 1.6, 7)) if at != 24 else ()))
add('fx', 27, noise_rise(1.0, 400, 13000), .20)

# ==== 28 to 32: it is alive
strike(28, .8)
for i, at in enumerate((28, 30)):
    chord = SONG[at]; drum_bar(at, kick_on=(0, 4, 8, 12) if i == 0 else (0, 4, 8), fill=False); bass_bar(at, chord[1]); stab_bar(at, chord[0], 3600, gain=.30); hook_bar(at, chord, .15); hook_bar(at, chord, .06, 1.6, 12)
play(GLOCK, [(at + swing(k), m + 12, .3, .6) for at in (28, 30) for k, m in zip(STEPS, HOOK[id(SONG[at])])], 'lead', .20, SPACE)
play(CHOIR, [(at + d, m + 12, .22, .72) for at in (28, 30) for d in (0, .375, 1.25) for m in SONG[at][0][1:]], 'lead', .24, SPACE)
for at, name, g in ((28.5, 'w_boop', .9), (29, 'w_giggle', .9), (29.95, 'w_whirl', 1.0), (31, 'w_huff', .9)): add('fx', at, app(name), g)
add('fx', 31.0, whoosh(1.0, .9, 5000), .2)

# ==== 32 to 36: the quiet part, about trust
add('fx', 32, impact(2.6), .30)
play(PIANO, [(32, 41, 2, .56), (32, 60, 1.9, .46), (32, 67, 1.9, .46), (32, 72, .9, .66), (32.5, 75, .5, .5), (33, 80, .9, .62), (33.5, 79, .6, .54), (34, 37, 2, .58), (34, 60, 1.6, .5), (34, 65, 1.6, .5), (34, 80, .8, .66), (34.5, 82, .5, .6), (35, 84, .9, .70)], 'air', .70, HALL)
play(STRINGS, [(32, m, 2.05, .46) for m in (53, 60, 68)] + [(34, m, 1.8, .66) for m in (49, 56, 65, 72)], 'air', .40, HALL)
for k in (32, 33, 34, 34.5, 35): add('boom', k, kick(.6), .30); add('boom', k + .16, kick(.5), .14)
add('fx', 34, noise_rise(1.8, 260, 13000), .22)
for i in range(12): add('drums', 35 + i * .0625, clap(), .03 + .02 * i, .3 * (-1) ** i)

# ==== 36 to 44: everything, then the name
strike(36)
for i, at in enumerate((36, 38, 40)):
    chord = SONG[at]; drum_bar(at, fill=i == 1, kick_on=(0, 4, 8, 12) if i < 2 else (0, 4, 8, 12, 14)); bass_bar(at, chord[1]); stab_bar(at, chord[0], 4200, gain=.32); hook_bar(at, chord, .155); hook_bar(at, chord, .07, 1.6, 12)
play(STRINGS, [(at, m, 2.0, .74) for at in (36, 38, 40) for m in [SONG[at][1] + 12] + [x + 12 for x in SONG[at][0][1:]]], 'chords', .32, SPACE)
play(CHOIR, [(at + d, m + 12, .22, .74) for at in (36, 38, 40) for d in (0, .375, 1.25) for m in SONG[at][0][1:]], 'lead', .26, SPACE)
play(GLOCK, [(at + swing(k), m + 12, .3, .62) for at in (36, 38, 40) for k, m in zip(STEPS, HOOK[id(SONG[at])])], 'lead', .20, SPACE)
for i, at in enumerate((36.0, 36.25, 36.5)): add('fx', at, pop(440 + 110 * i, 820 + 200 * i), .22, -.5 + .5 * i)
add('fx', 37.6, whoosh(.8, .5, 8000), .3); strike(38, .5)
strike(42, .75)
play(PIANO, [(42, m, 2, .66) for m in (32, 44, 60, 63, 67, 72)] + [(42.25, 75, 1.7, .5), (42.5, 79, 1.5, .5), (42.75, 84, 1.2, .54)], 'air', .62, HALL)
play(STRINGS, [(42, m, 1.1, .56) for m in (44, 56, 63, 67, 72)], 'air', .36, HALL)
add('fx', 42, app('soft_used'), .5)

# ==== Mix. Everything but the drums makes room for the kick.
duck = np.ones(N)
for k in kicks:
    i = int(k * SR); d = T(.34); n = min(len(d), N - i); duck[i:i + n] = np.minimum(duck[i:i + n], .22 + .78 * np.clip(d[:n] / .27, 0, 1) ** 1.6)
soft = (.35 + .65 * duck)[:, None]; duck = duck[:, None]
BUS['bass'] = band(BUS['bass'], 32) * duck
BUS['chords'] = run(band(BUS['chords'], 170) * duck, Chorus(rate_hz=.5, depth=.15, mix=.25), Reverb(room_size=.5, wet_level=.14, dry_level=.88))
BUS['lead'] = run(band(BUS['lead'], 240) * soft, Delay(delay_seconds=.375, feedback=.28, mix=.17), Reverb(room_size=.62, wet_level=.17, dry_level=.88, width=1))
BUS['drums'] = run(BUS['drums'], Reverb(room_size=.25, wet_level=.07, dry_level=.95), Compressor(-16, 2.5, 6, 90))
BUS['fx'] = run(BUS['fx'], Reverb(room_size=.6, wet_level=.16, dry_level=.9))
LEVEL = {'kick': .60, 'drums': 1.35, 'bass': .72, 'chords': 2.5, 'lead': 2.0, 'air': 1.45, 'fx': 1.0, 'boom': .85}
if os.environ.get('STEMS'): print({k: round(20 * np.log10(np.sqrt((b[int(16 * SR):int(20 * SR)] ** 2).mean()) * LEVEL[k] + 1e-9), 1) for k, b in BUS.items()})
mix = sum(BUS[k] * g for k, g in LEVEL.items())
end = np.ones(N); n = int(.9 * SR); end[-n:] = np.cos(np.linspace(0, np.pi / 2, n)) ** 2
mix = run(mix * end[:, None], HighpassFilter(28), LowShelfFilter(90, 1.0), PeakFilter(320, -2.0, .8), HighShelfFilter(8500, 2.0), Compressor(-14, 1.8, 25, 160))
# A limiter that looks 6 ms ahead: peaks are turned down softly, nothing is cut off.
mix *= float(os.environ.get('LOUD', .92)); w = int(.006 * SR); peak = maximum_filter1d(np.abs(mix).max(1), 2 * w + 1); g = np.minimum(1, .76 / np.maximum(peak, 1e-9)); g = minimum_filter1d(g, w); g = np.convolve(g, np.hanning(w) / np.hanning(w).sum(), 'same'); mix *= g[:, None]
with wave.open(sys.argv[1], 'wb') as w: w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes((np.clip(mix, -1, 1) * 32767).astype('<i2').tobytes())
