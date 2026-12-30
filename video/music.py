"""The music and sounds of the film, made from nothing but sums. 120 beats a minute, 32 seconds. Usage: music.py out.wav"""
import sys, wave
import numpy as np

SR, LENGTH, BEAT = 48000, 32.0, .5
N = int(SR * LENGTH)
rng = np.random.default_rng(8)
music, room, fx = np.zeros((N, 2)), np.zeros((N, 2)), np.zeros((N, 2))
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
T = lambda d: np.arange(int(d * SR)) / SR


def add(bus, at, x, gain=1.0, pan=0.0):
    i = int(at * SR); n = min(len(x), N - i)
    if n > 0:
        a = (pan + 1) * np.pi / 4
        bus[i:i + n, 0] += x[:n] * gain * np.cos(a) * 1.414; bus[i:i + n, 1] += x[:n] * gain * np.sin(a) * 1.414


def soft(x, cut):
    """Low-pass, by leaving the high part of the spectrum out."""
    f = np.fft.rfft(x); k = np.fft.rfftfreq(len(x), 1 / SR); return np.fft.irfft(f / (1 + (k / cut) ** 4), len(x))


def pluck(m, d=.7, bright=5.0):
    t = T(d); f = hz(m)
    x = sum(np.sin(2 * np.pi * f * k * t + k) * np.exp(-t * (4 + k * bright)) / k for k in range(1, 7))
    return x * np.minimum(1, t / .003) * np.minimum(1, (d - t) / .05)


def pad(ms, d):
    t = T(d); x = np.zeros_like(t)
    for m in ms:
        for c in (-.06, .05): x += sum(np.sin(2 * np.pi * hz(m + c) * k * t + m * k) / k ** 2 for k in (1, 2, 3))
    return x * np.minimum(1, t / .35) * np.minimum(1, (d - t) / .5)


def bass(m, d):
    t = T(d); return np.tanh(1.6 * np.sin(2 * np.pi * hz(m) * t) + .3 * np.sin(4 * np.pi * hz(m) * t)) * np.minimum(1, t / .008) * np.minimum(1, (d - t) / .04)


def kick():
    t = T(.32); return np.sin(2 * np.pi * (46 * t + 5.2 * (1 - np.exp(-t * 34)))) * np.exp(-t * 11) + .2 * rng.standard_normal(len(t)) * np.exp(-t * 500)


def clap():
    t = T(.22); x = rng.standard_normal(len(t)); x = soft(x, 5200) - soft(x, 900); return x * (np.exp(-t * 26) + .6 * np.exp(-((t - .012) * 300) ** 2))


def hat(d=.05):
    t = T(d); x = rng.standard_normal(len(t)); return (x - soft(x, 7500)) * np.exp(-t * 70)


def whoosh(d, up=True):
    t = T(d); x = rng.standard_normal(len(t)); p = t / d; lo, hi = soft(x, 700), soft(x, 4200) - soft(x, 700)
    q = p if up else 1 - p; return (lo * (1 - q) + hi * q) * np.sin(np.pi * p ** (1.6 if up else .7)) ** 2


def pop(f=520, g=900):
    t = T(.14); return np.sin(2 * np.pi * (f * t + (g - f) * t * t / .28)) * np.exp(-t * 30) * np.minimum(1, t / .002)


def click(f=2400):
    t = T(.03); return (np.sin(2 * np.pi * f * t) * .5 + .5 * rng.standard_normal(len(t))) * np.exp(-t * 260)


def shimmer(ms):
    for i, m in enumerate(ms): yield i * .055, pluck(m, 1.1, 2.0)


# Am9  Fmaj7  Cmaj7  G6, two bars of four beats each half as long as usual: warm and forward.
CHORDS = [([57, 60, 64, 71], 33), ([53, 57, 60, 64], 29), ([55, 60, 64, 71], 36), ([55, 59, 62, 64], 31)]
RIFF = [0, 2, 1, 3, 2, 1, 3, 2]

# The hook: a held breath
add(music, 0, soft(pad([45, 52, 57], 4.2), 700), .05)
for b in range(8): add(fx, b * .5, click(1300), .10, -.3 if b % 2 else .3)
for a, n in [(.5, 9), (1.65, 7), (2.5, 11)]:
    for k in range(n): add(fx, a + k * .06, click(1700 + 500 * rng.random()), .22, .2)
for a, n in [(1.25, 9), (2.2, 7), (3.15, 11)]:
    for k in range(n): add(fx, a + k * .03, click(900), .13, -.2)
for k, at in enumerate([.25, .75, 1.25, 1.5, 1.75, 2, 2.25, 2.5, 2.75, 3]): add(fx, at, pop(420 + 45 * k, 760 + 70 * k), .16 + .022 * k, .5 if k % 2 else -.5)
# The W: rush in, lock, name
add(fx, 3.4, whoosh(1.3), .42); add(fx, 4.72, kick(), .8)
for d, x in shimmer([69, 76, 81, 88]): add(room, 4.95 + d, x, .10, .2)
add(fx, 5.35, whoosh(.95), .28)
for i in range(8): add(music, 5 + i * .125, hat(), .05 + i * .012)

# The body, from 6 to 22, and its return for the end
def groove(start, bars, drums=1.0, full=True):
    for b in range(bars):
        at = start + b * 2; ms, root = CHORDS[b % 4]
        add(music, at, soft(pad(ms, 2.3), 1500), .036)
        for i in range(4):
            k = at + i * BEAT
            if drums: add(music, k, kick(), .62 * drums)
            if drums and i % 2: add(music, k, clap(), .20 * drums, .05)
            if drums: add(music, k + .25, hat(), .13 * drums, .25)
        for k, d in [(0, .42), (.75, .2), (1.25, .2), (1.5, .4)]: add(music, at + k, soft(bass(root, d), 420), .19)
        if full:
            for i in range(8): x = pluck(ms[RIFF[i]] + 12, .6); add(music, at + i * .25, x, .10 if i % 2 else .135, -.35 if i % 2 else .3); add(room, at + i * .25, x, .05)
groove(6, 8); groove(22, 2, drums=0, full=False); groove(26, 2)
for i, m in enumerate([76, 79, 83, 81, 79, 76, 74, 76]): add(room, 14 + i, pluck(m, 1.6, 2.5), .10, .1)
for i, m in enumerate([69, 76, 72, 79]): add(room, 22 + i, pluck(m, 1.8, 2.0), .13)
add(music, 30, soft(pad([57, 60, 64, 71, 76], 2.0), 1700), .055); add(music, 30, kick(), .6); add(music, 30, soft(bass(33, 1.6), 400), .26)
for d, x in shimmer([69, 72, 76, 83, 88]): add(room, 30 + d, x, .13)

# What happens on screen
for t in (6.9, 14.0): add(fx, t, pop(), .30)
for t in (7.75, 12.0, 13.0, 14.5, 15.8, 25.25, 30.0): add(fx, t, click(1500), .45); add(fx, t, pop(240, 420), .2)
for t in (7.8, 8.5, 14.55, 16.25, 18.5, 20.5, 30.6): add(fx, t, pop(300, 620), .22)
for t in (10.0, 11.0, 11.55): add(fx, t, whoosh(.18), .18)
add(fx, 12.05, pop(620, 980), .22); add(fx, 13.02, pop(480, 1300), .34); add(fx, 13.05, whoosh(.75), .30)
for t in (15.35, 15.45, 17.8, 19.8): add(fx, t, click(3000), .32)
for t in (15.95, 18.15, 20.15): add(fx, t - .1, whoosh(.7), .34); add(fx, t, kick(), .35)
add(fx, 21.45, whoosh(.9, False), .34); add(fx, 25.75, whoosh(.6), .22); add(fx, 27.6, whoosh(.5), .18)
for i in range(4): add(fx, 22.35 + i * .22, pop(400 + i * 60, 700 + i * 90), .18)
add(fx, 23.45, whoosh(.5), .18); add(fx, 24.75, click(2600), .3)
for i in range(3): add(fx, 26 + i * .16, pop(420 + i * 90, 820 + i * 160), .30, (i - 1) * .4)
add(fx, 28.2, whoosh(1.0), .24); add(fx, 29.0, pop(500, 1200), .28)

# A small room: a decaying cloud of echoes
t = T(1.6); wet = np.zeros_like(room)
for c in (0, 1):
    ir = soft(rng.standard_normal(len(t)), 5000) * np.exp(-t * 3.6); ir /= np.sqrt((ir ** 2).sum()); size = 2 ** int(np.ceil(np.log2(N + len(t))))
    wet[:, c] = np.fft.irfft(np.fft.rfft(room[:, c] + music[:, c] * .12 + fx[:, c] * .22, size) * np.fft.rfft(ir, size), size)[:N]

# The kick makes the rest give way a little
duck = np.ones(N)
for k in [6 + i * BEAT for i in range(32)] + [26 + i * BEAT for i in range(8)]:
    i = int(k * SR); d = T(.3); duck[i:i + len(d)] = np.minimum(duck[i:i + len(d)], 1 - .28 * np.exp(-d * 12))
mix = (music + room) * duck[:, None] + wet * .55 + fx
end = np.ones(N); tail = int(.9 * SR); end[-tail:] = np.linspace(1, 0, tail) ** 1.5
mix = np.tanh(mix * end[:, None] * 1.25); mix *= .89 / np.abs(mix).max()
with wave.open(sys.argv[1], 'wb') as f:
    f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR); f.writeframes((mix * 32767).astype('<i2').tobytes())
