"""Rebuild the Slime Merge SoundPool samples with the Python standard library."""
from math import exp, sin, tau
from pathlib import Path
import struct
import wave

RATE = 44100
RAW = Path(__file__).resolve().parents[1] / "res" / "raw"


def note(t, hz, slide, glide, decay, attack=.003):
    if t <= 0:
        return 0
    phase = tau * (hz*t + slide*glide*(1-exp(-t/glide)))
    return (1-exp(-t/attack))*exp(-t/decay)*(sin(phase)+.12*sin(2*phase))


def land(t):
    # Falling body and a smaller bubble rebounding off the surface.
    return (note(t, 138, 295, .018, .046)
            + .38*note(t-.032, 360, -195, .022, .035)
            + .15*note(t-.061, 560, -280, .016, .025))


def merge(t):
    # Rising double pop resolving into a soft major chord.
    return (.8*note(t, 392, -226, .022, .065)
            + .68*note(t-.052, 659.25, -270, .016, .082)
            + .44*note(t-.102, 784, -95, .009, .083)
            + .16*note(t-.109, 1568, 0, .01, .053, .009))


def render(fn, duration):
    samples = [fn(i/RATE)*min(1, (duration-i/RATE)/.018)
               for i in range(round(duration*RATE))]
    gain = 20500/max(map(abs, samples))
    with wave.open(str(RAW / f"slime_{fn.__name__}.wav"), "wb") as out:
        out.setparams((1, 2, RATE, 0, "NONE", "NONE"))
        out.writeframes(struct.pack(f"<{len(samples)}h", *(round(x*gain) for x in samples)))


render(land, .21)
render(merge, .46)
