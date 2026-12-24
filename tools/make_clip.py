"""Turns the pictures from ClipMaker into docs/clip.gif. Needs Pillow (pip install pillow)."""
from pathlib import Path

from PIL import Image

project = Path(__file__).parent.parent
pictures = sorted((project / "build/run/clientGameTest/screenshots").glob("*clip*.png"))
if not pictures:
    raise SystemExit("No pictures yet. First run: gradlew runClientGameTest -Ponly=ClipMaker")

frames = [Image.open(picture).convert("RGB") for picture in pictures]
# One set of 256 colors for the whole clip, so they don't flicker. It comes from pictures all through the clip:
# the green line, for example, only shows while the program is running.
samples = frames[::6]
sheet = Image.new("RGB", (frames[0].width, frames[0].height * len(samples)))
for i, sample in enumerate(samples):
    sheet.paste(sample, (0, i * sample.height))
colors = sheet.quantize(256, method=Image.Quantize.MAXCOVERAGE)
frames = [frame.quantize(palette=colors, dither=Image.Dither.NONE) for frame in frames]
clip = project / "docs/clip.gif"
frames[0].save(clip, save_all=True, append_images=frames[1:], duration=100, loop=0, optimize=True)
print(f"{clip}: {len(frames)} pictures, {clip.stat().st_size / 1_000_000:.1f} MB")
