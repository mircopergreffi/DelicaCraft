#!/usr/bin/env python3
"""Synthesizes the Delica's engine sounds: a four-cylinder turbodiesel.

Run:  python tools/generate_sounds.py   (needs numpy, and ffmpeg on the PATH)

Three loops are made, at a low, a middle and a high engine speed; the game crossfades between
them and changes their pitch. Each comes twice: as heard from outside and from the cabin.
Everything is periodic over the length of a loop (the noise is filtered circularly), so the
loops repeat without a click.
"""
import subprocess
from pathlib import Path

import numpy as np

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/delicacraft/sounds/engine"
RATE = 44100
CYLINDERS = 4
# The same speeds as in DelicaGearbox.Layer.
LOOPS = {"low": 1000, "mid": 1900, "high": 3000}
# How much each cylinder differs from the others; this gives the engine its uneven beat.
CYLINDER_LEVEL = [1.0, 0.82, 0.93, 0.76]


def filtered(signal, response):
    """Filters a loop as a circle: response maps frequencies in Hz to gains."""
    spectrum = np.fft.rfft(signal)
    frequencies = np.fft.rfftfreq(len(signal), 1 / RATE)
    return np.fft.irfft(spectrum * response(frequencies), len(signal))


def band(low, high):
    return lambda f: 1 / (1 + (low / np.maximum(f, 1e-3)) ** 6) / (1 + (f / high) ** 6)


def ring(frequency, decay, length):
    """The sound of something struck once: a dying sine."""
    t = np.arange(length) / RATE
    return np.sin(2 * np.pi * frequency * t) * np.exp(-t / decay)


def circular_convolve(impulses, response):
    padded = np.zeros(len(impulses))
    np.add.at(padded, np.arange(len(response)) % len(impulses), response)
    return np.fft.irfft(np.fft.rfft(impulses) * np.fft.rfft(padded), len(impulses))


def unit(signal):
    return signal / np.sqrt(np.mean(signal ** 2))


def engine(rpm, rng):
    cycle = 120.0 / rpm  # two turns of the crankshaft, in which every cylinder fires once
    cycles = round(2.0 / cycle)
    length = round(cycles * cycle * RATE)

    thumps = np.zeros(length)
    knocks = np.zeros(length)
    for firing in range(cycles * CYLINDERS):
        jitter = rng.normal(0, 0.012)
        at = int((firing + jitter) / (cycles * CYLINDERS) * length) % length
        level = CYLINDER_LEVEL[firing % CYLINDERS] * (1 + rng.normal(0, 0.07))
        thumps[at] += level
        knocks[at] += level * (1 + rng.normal(0, 0.2))

    # The exhaust and the body of the engine ring at their own pitches, whatever the speed.
    body = sum(gain * circular_convolve(thumps, ring(frequency, decay, RATE // 4))
               for frequency, decay, gain in ((68, 0.030, 1.0), (132, 0.018, 0.8), (290, 0.009, 0.45)))
    # Diesel clatter: a short burst of hiss at every ignition.
    envelope = circular_convolve(knocks, np.exp(-np.arange(RATE // 20) / (RATE * 0.0035)))
    clatter = filtered(envelope * rng.normal(0, 1, length), band(1100, 4200))
    # Induction and fan noise, growing with speed.
    rush = filtered(rng.normal(0, 1, length), band(180, 1600))

    # Turbo whistle, on a whole number of periods so that it loops.
    t = np.arange(length) / length
    whistle_hz = 900 + rpm * 0.75
    whistle = np.sin(2 * np.pi * round(whistle_hz * length / RATE) * t)

    fast = (rpm - 1000) / 2000
    return (unit(body) * 1.0
            + unit(clatter) * (0.55 - 0.2 * fast)
            + unit(rush) * (0.12 + 0.3 * fast)
            + unit(whistle) * (0.015 + 0.07 * fast))


def cabin(signal):
    """Through the bulkhead: the highs are gone and the body booms a little."""
    def response(f):
        boom = 1 + 0.9 * np.exp(-((f - 90) / 50) ** 2)
        return boom / (1 + (f / 380) ** 3)
    return filtered(signal, response)


def finish(signal, loudness):
    signal = filtered(signal, band(30, 9000))
    signal = np.tanh(unit(signal) * loudness * 1.1) / 1.1
    return (np.clip(signal, -1, 1) * 32000).astype("<i2")


def save(name, samples):
    path = OUT / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "4", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(path)],
                   input=samples.tobytes(), check=True)
    decoded = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "s16le", "-"],
                             capture_output=True, check=True).stdout
    print(f"{path.name}: {len(samples)} samples, {len(decoded) // 2} decoded, {path.stat().st_size} bytes")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, rpm in LOOPS.items():
        outside = engine(rpm, np.random.default_rng(rpm))
        save(name, finish(outside, 0.30))
        save(f"{name}_cabin", finish(cabin(outside), 0.30))


if __name__ == "__main__":
    main()
