"""Draw the iOS app icon (1024 px, opaque) from the Android adaptive icon: the coral full stop on cream.

  py tools/ios-icon.py   -> iosApp/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png

Same geometry as app/src/main/res/drawable/ic_launcher_foreground.xml: a circle of radius 14 at the centre of the
108 dp canvas, of which the launcher shows the middle 72 dp (also the Play icon, store/png/icon-512.png).
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "iosApp/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png"
BACKGROUND = (0xFB, 0xF7, 0xF2)  # @color/launcher_background
FOREGROUND = (0xF3, 0xB6, 0xA4)  # @color/launcher_foreground
SIZE, SCALE = 1024, 4

big = SIZE * SCALE
image = Image.new("RGB", (big, big), BACKGROUND)
radius = 14 / 72 * big
centre = big / 2
ImageDraw.Draw(image).ellipse((centre - radius, centre - radius, centre + radius, centre + radius), fill=FOREGROUND)
image.resize((SIZE, SIZE), Image.LANCZOS).save(OUT, optimize=True)
print(f"written: {OUT.relative_to(ROOT)}")
