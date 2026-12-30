"""What the film (music.py) and the app (sounds.py) are played on, so that both sound the same. Nothing but sums."""
import numpy as np

SR = 48000
rng = np.random.default_rng(8)
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
T = lambda d: np.arange(int(d * SR)) / SR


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
