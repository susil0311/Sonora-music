"""Generate the original, seamless Sonora Rooms ambience assets.

Requires numpy and ffmpeg with libvorbis. No source recordings or network.
Run from the repository root: python tools/generate_room_ambience.py
"""
from pathlib import Path
import subprocess
import numpy as np

RATE = 22050
SECONDS = 16
N = RATE * SECONDS
rng = np.random.default_rng(20261219)
time = np.arange(N) / RATE
freq = np.fft.rfftfreq(N, 1 / RATE)
output = Path("app/src/main/res/raw")


def noise(low, high, slope):
    # A periodic spectrum makes the last sample lead naturally into the first.
    spectrum = np.fft.rfft(rng.normal(size=N))
    weights = (np.maximum(freq, 25) / 1000) ** slope
    weights *= (1 - np.exp(-(freq / low) ** 2)) * np.exp(-(freq / high) ** 4)
    signal = np.fft.irfft(spectrum * weights, n=N)
    return signal / max(np.std(signal), 1e-9)


def accents(count, decay, low, high):
    signal = np.zeros(N)
    for index in rng.integers(0, N, size=count):
        signal[index] += rng.uniform(0.15, 1.0)
    kernel = np.zeros(N)
    samples = int(RATE * decay)
    kernel[:samples] = rng.normal(size=samples) * np.exp(-np.arange(samples) / (samples / 5))
    filtered = np.fft.irfft(np.fft.rfft(signal) * np.fft.rfft(kernel) *
                            (1 - np.exp(-(freq / low) ** 2)) *
                            np.exp(-(freq / high) ** 4), n=N)
    return filtered / max(np.std(filtered), 1e-9)


def save(name, samples):
    samples = np.tanh(samples * 0.5)
    samples -= np.mean(samples)
    samples *= 0.55 / max(np.max(np.abs(samples)), 1e-9)
    pcm = np.round(samples * 32767).astype("<i2")
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y",
                    "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "pipe:0",
                    "-c:a", "libvorbis", "-q:a", "2", str(output / (name + ".ogg"))],
                   input=pcm.tobytes(), check=True)


save("room_rain", 0.65 * noise(180, 7200, -0.28) + 0.24 * noise(70, 900, -0.5)
     + 0.16 * accents(950, 0.019, 800, 6300))
save("room_focus", 0.82 * noise(65, 5400, -0.7) + 0.12 * noise(160, 850, -0.2))
swell = 0.65 + 0.35 * np.sin(2 * np.pi * time / 8 - 0.8)
save("room_ocean", swell * (0.8 * noise(75, 3200, -0.66) + 0.32 * noise(650, 6200, -0.18)))
save("room_fire", 0.46 * noise(75, 950, -0.45) + 0.13 * noise(200, 3600, -0.3)
     + 0.28 * accents(100, 0.035, 370, 5500))
