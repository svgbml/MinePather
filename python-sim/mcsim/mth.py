"""Float32 maths that matches Minecraft's Java code (Mth.sin/cos lookup table, float rounding)."""
import math
import struct

_F = struct.Struct("<f")


def f32(x):
    """Round a Python float to Java float precision."""
    return _F.unpack(_F.pack(x))[0]


SIN = [f32(math.sin(i * math.pi * 2.0 / 65536.0)) for i in range(65536)]
_K = f32(10430.378)
DEG = f32(f32(math.pi) / 180.0)  # (float)Math.PI / 180F


def sin(v):
    return SIN[int(f32(f32(v) * _K)) & 65535]


def cos(v):
    return SIN[int(f32(f32(f32(v) * _K) + 16384.0)) & 65535]
