"""Packs res/raw/puppy_mesh.bin for the website: docs/assets/puppy.bin. Run it after puppy.py, then stamp-site.py.

Neighbours in the mesh are nearly alike, so each column holds only the step from the row above, high bytes and low bytes
apart, and gzip makes little of that. Normals keep 9 bits, more than anyone can see. puppy.js turns it back.
"""
import gzip, struct
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parent.parent
raw = (ROOT / 'app/src/main/res/raw/puppy_mesh.bin').read_bytes()


def planes(column):
    step = np.diff(column.astype('<i2'), prepend=np.int16(0)).astype('<i2')
    folded = ((step << 1) ^ (step >> 15)).astype('<u2')  # small steps either way are small numbers
    return (folded & 255).astype('u1').tobytes() + (folded >> 8).astype('u1').tobytes()


out, o = b'', 0
while o < len(raw):
    points, corners, two = struct.unpack_from('<iii', raw, o); o += 12; wide = 16 if two else 8
    rows = np.frombuffer(raw, '<i2', points * wide, o).reshape(points, wide).copy(); o += points * wide * 2
    order = np.frombuffer(raw, '<u2', corners, o); o += corners * 2
    for c in [4, 5, 6] + ([12, 13, 14] if two else []): rows[:, c] = np.clip(np.round(rows[:, c] / 128.0) * 128, -32640, 32640)
    out += struct.pack('<iii', points, corners, two) + b''.join(planes(rows[:, c]) for c in range(wide)) + b''.join(planes(order.reshape(-1, 3)[:, k]) for k in range(3))
(ROOT / 'docs/assets/puppy.bin').write_bytes(gzip.compress(out, 9, mtime=0))
