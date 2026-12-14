"""Generate brand icons for HaiCubeMobile from the club emblem.

Usage: python scripts/make-icons.py
Requires Pillow.

Source artwork: branding/emblem.png (the Haicube Minecraft Association emblem).
"""
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageOps

ROOT = Path(__file__).resolve().parent.parent
EMBLEM = ROOT / "branding" / "emblem.png"
ASSETS = ROOT / "public" / "assets"
ANDROID_RES = ROOT / "android" / "app" / "src" / "main" / "res"
SUPERSAMPLE = 4
LIGHT_TOP = (252, 253, 255)
LIGHT_BOTTOM = (232, 242, 255)


def emblem(size: int) -> Image.Image:
    return Image.open(EMBLEM).convert("RGBA").resize((size, size), Image.Resampling.LANCZOS)


def background(size: int) -> Image.Image:
    """Soft blue-white field behind the emblem."""
    small = Image.new("RGB", (64, 64))
    pixels = small.load()
    for y in range(64):
        for x in range(64):
            t = y / 63
            pixels[x, y] = tuple(
                round(LIGHT_TOP[i] + (LIGHT_BOTTOM[i] - LIGHT_TOP[i]) * t)
                for i in range(3)
            )
    return small.resize((size, size), Image.Resampling.BICUBIC).convert("RGBA")


def make_icon(
    size: int,
    *,
    emblem_ratio: float = 0.84,
    shape: str = "rounded",
    radius_ratio: float = 0.22,
    with_background: bool = True,
    mono: bool = False,
) -> Image.Image:
    final = size * SUPERSAMPLE
    if with_background:
        canvas = background(final)
    else:
        canvas = Image.new("RGBA", (final, final), (0, 0, 0, 0))

    mark = emblem(round(final * emblem_ratio))
    if mono:
        mark = white_silhouette(mark)
    offset = ((final - mark.width) // 2, (final - mark.height) // 2)
    canvas.alpha_composite(mark, offset)

    if shape == "circle":
        mask = Image.new("L", (final, final), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, final - 1, final - 1], fill=255)
        canvas.putalpha(mask)
    elif shape == "rounded":
        mask = Image.new("L", (final, final), 0)
        ImageDraw.Draw(mask).rounded_rectangle(
            [0, 0, final - 1, final - 1],
            radius=round(final * radius_ratio),
            fill=255,
        )
        canvas.putalpha(mask)

    return canvas.resize((size, size), Image.Resampling.LANCZOS)


def save_png(image: Image.Image, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, optimize=True)
    print("wrote", path.relative_to(ROOT))


def white_silhouette(source: Image.Image) -> Image.Image:
    """Turn the blue emblem ink into a white alpha mask for notification/themed icons."""
    rgba = source.convert("RGBA")
    gray = ImageOps.grayscale(rgba.convert("RGB"))
    ink = gray.point(lambda value: max(0, min(255, round((235 - value) * 255 / 180))))
    alpha = ImageChops.multiply(ink, rgba.getchannel("A"))
    mask = Image.new("RGBA", rgba.size, (255, 255, 255, 0))
    mask.putalpha(alpha)
    return mask


def main() -> None:
    ASSETS.mkdir(parents=True, exist_ok=True)

    # In-app and browser mark (transparent corners, suitable on any theme).
    emblem(1024).save(ASSETS / "emblem.png", optimize=True)
    print("wrote public/assets/emblem.png")

    # PWA icons.
    save_png(make_icon(192), ASSETS / "icon-192.png")
    save_png(make_icon(512), ASSETS / "icon-512.png")
    save_png(
        make_icon(512, emblem_ratio=0.68, shape="none"),
        ASSETS / "maskable-512.png",
    )
    save_png(
        make_icon(180, emblem_ratio=0.82, shape="none"),
        ASSETS / "apple-touch-icon.png",
    )
    save_png(emblem(64), ASSETS / "favicon.png")

    # Android launcher icons (legacy fallback; API 26+ uses the adaptive icon).
    densities = {
        "mdpi": 48,
        "hdpi": 72,
        "xhdpi": 96,
        "xxhdpi": 144,
        "xxxhdpi": 192,
    }
    for density, px in densities.items():
        folder = ANDROID_RES / f"mipmap-{density}"
        save_png(make_icon(px, emblem_ratio=0.82), folder / "ic_launcher.png")
        save_png(
            make_icon(px, emblem_ratio=0.82, shape="circle"),
            folder / "ic_launcher_round.png",
        )

    # Adaptive icon foreground: 108dp canvas with 66dp safe circle (0.611).
    save_png(
        make_icon(432, emblem_ratio=0.61, shape="none", with_background=False),
        ANDROID_RES / "drawable-nodpi" / "ic_launcher_foreground.png",
    )
    save_png(
        make_icon(
            432,
            emblem_ratio=0.61,
            shape="none",
            with_background=False,
            mono=True,
        ),
        ANDROID_RES / "drawable-nodpi" / "ic_launcher_monochrome.png",
    )

    # In-app header/splash/about mark.
    save_png(emblem(512), ANDROID_RES / "drawable-nodpi" / "hcm_logo.png")

    # Notification small icon: a white silhouette of the emblem.
    save_png(
        white_silhouette(Image.open(EMBLEM)).resize((96, 96), Image.Resampling.LANCZOS),
        ANDROID_RES / "drawable-nodpi" / "ic_notification.png",
    )


if __name__ == "__main__":
    main()
