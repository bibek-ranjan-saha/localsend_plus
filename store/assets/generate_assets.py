#!/usr/bin/env python3
"""Generate the Play Store graphics for LocalSend Plus.

Outputs (all in store/assets/):
  screenshots/01-home.png ... 08-private.png   1920x1080 TV screenshots
  feature-graphic-1024x500.png                  Play feature graphic (uses the real app icon)
  tv-banner-1280x720.png                       Android TV store banner
  brand/app-icon-512.png                        (copied, verified)

The screenshots are composed from real app captures in screenshots/raw/.
Run from the repo root:

    python3 store/assets/generate_assets.py

Requires Pillow (pip install pillow). Fonts: Avenir Next / Helvetica Neue on
macOS, DejaVu Sans as a fallback elsewhere.
"""

from __future__ import annotations

import pathlib

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = pathlib.Path(__file__).resolve().parent
RAW = HERE / "screenshots" / "raw"
OUT = HERE
SHOTS = HERE / "screenshots"

SS = 2  # supersampling factor for composed graphics

# Brand palette (matches the launcher icon and in-app theme)
BG_TOP = (12, 18, 21)
BG_BOTTOM = (6, 8, 10)
TEAL = (24, 230, 197)
TEAL_DIM = (0, 191, 174)
WHITE = (244, 250, 249)
MUTED = (158, 176, 176)
LINE = (38, 52, 52)

FONT_CANDIDATES = [
    ("/System/Library/Fonts/Avenir Next.ttc", 8),  # Heavy
    ("/System/Library/Fonts/Avenir Next.ttc", 2),  # Demi Bold
    ("/System/Library/Fonts/HelveticaNeue.ttc", 1),
    ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 0),
]
BODY_CANDIDATES = [
    ("/System/Library/Fonts/Avenir Next.ttc", 7),
    ("/System/Library/Fonts/Avenir Next.ttc", 5),
    ("/System/Library/Fonts/HelveticaNeue.ttc", 0),
    ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 0),
]


def font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont:
    for path, index in FONT_CANDIDATES if bold else BODY_CANDIDATES:
        try:
            return ImageFont.truetype(path, size, index=index)
        except OSError:
            continue
    return ImageFont.load_default()


def lerp(a, b, t: float) -> tuple[int, int, int]:
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def vertical_gradient(w: int, h: int, top, bottom) -> Image.Image:
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        c = lerp(top, bottom, y / max(1, h - 1))
        for x in range(w):
            px[x, y] = c
    return img


def add_glow(base: Image.Image, cx: int, cy: int, radius: int, color, alpha: int) -> None:
    """Paste a soft radial glow using a blurred filled ellipse."""
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=(*color, alpha))
    layer = layer.filter(ImageFilter.GaussianBlur(radius // 2))
    base.alpha_composite(layer)


def draw_mark(canvas: Image.Image, cx: float, cy: float, size: float) -> None:
    """Draw the app mark (segmented ring + core + plus badge) on `canvas`.

    `size` is the outer diameter of the ring; the plus badge extends slightly
    beyond it, matching drawable/ic_launcher_foreground.xml proportions.
    """
    d = ImageDraw.Draw(canvas)
    scale = size / 432.0
    stroke = 29 * scale
    ring_r = 103 * scale
    core_r = 57 * scale
    badge_r = 54 * scale
    badge_cx = cx + (314 - 190.5) * scale
    badge_cy = cy + (303 - 190.5) * scale

    # Segmented ring: seven arcs with even gaps.
    box = (cx - ring_r, cy - ring_r, cx + ring_r, cy + ring_r)
    segments, gap = 7, 13.0
    sweep = (360.0 - segments * gap) / segments
    start = -90 - sweep / 2
    for i in range(segments):
        a0 = start + i * (sweep + gap)
        d.arc(box, a0, a0 + sweep, fill=TEAL, width=int(round(stroke)))

    # Core disc and plus badge.
    d.ellipse((cx - core_r, cy - core_r, cx + core_r, cy + core_r), fill=TEAL)
    d.ellipse(
        (badge_cx - badge_r, badge_cy - badge_r, badge_cx + badge_r, badge_cy + badge_r),
        fill=TEAL_DIM,
    )
    arm = 23 * scale
    d.line(
        [(badge_cx - arm, badge_cy), (badge_cx + arm, badge_cy)],
        fill=(255, 255, 255),
        width=int(round(13 * scale)),
    )
    d.line(
        [(badge_cx, badge_cy - arm), (badge_cx, badge_cy + arm)],
        fill=(255, 255, 255),
        width=int(round(13 * scale)),
    )


def rounded_mask(size: tuple[int, int], radius: int) -> Image.Image:
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius, fill=255)
    return mask


def draw_screenshot_card(
    base: Image.Image, shot: Image.Image, x: int, y: int, w: int, h: int
) -> None:
    """Place a screenshot in a rounded card with a soft shadow and hairline border."""
    radius = 26 * SS
    card = shot.convert("RGB").resize((w, h), Image.LANCZOS)
    mask = rounded_mask((w, h), radius)
    card = card.convert("RGBA")
    card.putalpha(mask)

    shadow = Image.new("RGBA", base.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle((x, y + 18 * SS, x + w, y + h + 18 * SS), radius, fill=(0, 0, 0, 190))
    base.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(26 * SS)))

    base.alpha_composite(card, (x, y))

    d = ImageDraw.Draw(base)
    d.rounded_rectangle(
        (x, y, x + w - 1, y + h - 1), radius, outline=(*LINE, 190), width=max(2, SS)
    )


def wrap(text: str, fnt: ImageFont.FreeTypeFont, max_width: int) -> list[str]:
    lines: list[str] = []
    for paragraph in text.split("\n"):
        words, line = paragraph.split(), ""
        for word in words:
            candidate = f"{line} {word}".strip()
            if fnt.getlength(candidate) <= max_width or not line:
                line = candidate
            else:
                lines.append(line)
                line = word
        lines.append(line)
    return lines


def load_app_icon(size: int, radius: int) -> Image.Image:
    """Load the real 512 px app icon and round it into a launcher-style tile."""
    icon = Image.open(HERE / "brand" / "app-icon-512.png").convert("RGB")
    icon = icon.resize((size, size), Image.LANCZOS).convert("RGBA")
    icon.putalpha(rounded_mask((size, size), radius))
    return icon


def paste_icon_tile(
    base: Image.Image, x: int, y: int, size: int, radius: int, glow: bool = True
) -> None:
    """Composite the app icon with a soft drop shadow, rim light and teal glow."""
    if glow:
        add_glow(base, x + size // 2, y + size // 2, int(size * 0.78), (0, 150, 130), 52)

    shadow = Image.new("RGBA", base.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle(
        (x, y + int(size * 0.07), x + size, y + size + int(size * 0.07)),
        radius,
        fill=(0, 0, 0, 205),
    )
    base.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(int(size * 0.10))))

    icon = load_app_icon(size, radius)
    base.alpha_composite(icon, (x, y))

    rim = Image.new("RGBA", base.size, (0, 0, 0, 0))
    ImageDraw.Draw(rim).rounded_rectangle(
        (x, y, x + size - 1, y + size - 1),
        radius,
        outline=(255, 255, 255, 40),
        width=max(1, SS),
    )
    base.alpha_composite(rim)


def draw_left_column(
    base: Image.Image, eyebrow: str, headline: str, body: str
) -> None:
    W = base.size[0]
    margin = 108 * SS
    max_text = 560 * SS
    d = ImageDraw.Draw(base)

    # Brand lockup
    draw_mark(base, margin + 26 * SS, 112 * SS, 52 * SS)
    d.text(
        (margin + 76 * SS, 96 * SS),
        "LocalSend Plus",
        font=font(27 * SS, bold=True),
        fill=WHITE,
    )

    # Eyebrow with manual letterspacing
    ex, ey = margin, 286 * SS
    spacing = 3.4 * SS
    ef = font(20 * SS, bold=True)
    for ch in eyebrow.upper():
        d.text((ex, ey), ch, font=ef, fill=TEAL)
        ex += ef.getlength(ch) + spacing

    # Headline — auto-fit so long lines never run into the screenshot card.
    size = 66
    while size > 40:
        hf = font(size * SS, bold=True)
        if max(hf.getlength(line) for line in headline.split("\n")) <= max_text:
            break
        size -= 2
    y = 328 * SS
    line_height = int(size * 1.18) * SS
    for line in headline.split("\n"):
        d.text((margin, y), line, font=hf, fill=WHITE)
        y += line_height

    # Body
    bf = font(27 * SS)
    y += 18 * SS
    for line in wrap(body, bf, max_text):
        d.text((margin, y), line, font=bf, fill=MUTED)
        y += 40 * SS

    # Footer
    ff = font(20 * SS)
    d.text(
        (margin, 968 * SS),
        "Open source  •  No ads",
        font=ff,
        fill=(118, 137, 137),
    )


SLIDES = [
    (
        "01-home.png",
        "01-home-dark.png",
        "Android TV file sharing",
        "Send files\nto your TV",
        "Phones, laptops and PCs send straight to the TV over Wi-Fi. "
        "No internet needed.",
    ),
    (
        "02-receive.png",
        "02-incoming.png",
        "Automatic discovery",
        "Your TV shows\nup automatically",
        "Open any LocalSend-compatible app on the same Wi-Fi, pick the TV, and send.",
    ),
    (
        "03-progress.png",
        "03-progress.png",
        "Live transfer progress",
        "Watch every\nfile arrive",
        "Real-time progress with speed, time remaining and SHA-256 verification.",
    ),
    (
        "04-file-manager.png",
        "04-file-manager.png",
        "Built-in file manager",
        "A file manager\nfor the remote",
        "Browse storage, preview photos, search, favourite and multi-select — all "
        "with the D-pad.",
    ),
    (
        "05-complete.png",
        "05-complete.png",
        "Choose the save folder",
        "Saved where\nyou choose",
        "Open received files, send them on, or move them anywhere from the "
        "built-in manager.",
    ),
    (
        "06-customize.png",
        "06-appearance.png",
        "Make it yours",
        "Make it yours",
        "Light and dark themes, 8 accent colours and a Simple UI mode for older TVs.",
    ),
    (
        "07-language.png",
        "07-home-light.png",
        "Light & dark",
        "44 languages.\nOne remote.",
        "Light mode for bright rooms, plus a per-app language picker.",
    ),
    (
        "08-private.png",
        "08-how-it-works.png",
        "Private by design",
        "Files stay\non your network",
        "Direct device-to-device transfers. No cloud upload, no account, no ads.",
    ),
]


def build_screenshots() -> None:
    W, H = 1920 * SS, 1080 * SS
    for out_name, raw_name, eyebrow, headline, body in SLIDES:
        shot = Image.open(RAW / raw_name)
        if shot.size != (1920, 1080):
            shot = shot.resize((1920, 1080), Image.LANCZOS)

        base = vertical_gradient(W, H, BG_TOP, BG_BOTTOM).convert("RGBA")
        add_glow(base, int(W * 0.72), int(H * 0.34), 520 * SS, (0, 120, 110), 58)
        add_glow(base, int(W * 0.06), int(H * 0.98), 420 * SS, (10, 70, 90), 40)

        # Card: 16:9, right aligned inside an 84 px safe-ish margin.
        card_w = 1080 * SS
        card_h = round(card_w * 9 / 16)
        card_x = W - card_w - 96 * SS
        card_y = (H - card_h) // 2
        draw_screenshot_card(base, shot, card_x, card_y, card_w, card_h)

        draw_left_column(base, eyebrow, headline, body)

        base.convert("RGB").resize((1920, 1080), Image.LANCZOS).save(
            SHOTS / out_name, optimize=True
        )
        print("screenshot", out_name)


def build_feature_graphic() -> None:
    W, H = 1024 * SS, 500 * SS
    img = vertical_gradient(W, H, (13, 22, 25), (5, 7, 9)).convert("RGBA")

    # Atmospheric glows: teal at the icon, cool blue in the far corner.
    add_glow(img, 168 * SS, 120 * SS, 330 * SS, (0, 130, 118), 48)
    add_glow(img, 250 * SS, 470 * SS, 300 * SS, (0, 85, 85), 34)
    add_glow(img, 1040 * SS, 500 * SS, 320 * SS, (8, 60, 85), 42)

    # Faint dot matrix for texture. Alpha stays low so the copy stays crisp.
    dots = Image.new("RGBA", img.size, (0, 0, 0, 0))
    dd = ImageDraw.Draw(dots)
    step, dot_r = 32 * SS, 1.8 * SS
    for yy in range(step // 2, H, step):
        for xx in range(step // 2, W, step):
            dd.ellipse((xx - dot_r, yy - dot_r, xx + dot_r, yy + dot_r), fill=(150, 220, 212, 11))
    img.alpha_composite(dots)

    # Oversized brand ring, cropped by the right edge.
    ring = Image.new("RGBA", img.size, (0, 0, 0, 0))
    rd = ImageDraw.Draw(ring)
    cx, cy, ring_r = 1120 * SS, 250 * SS, 285 * SS
    segments, gap = 7, 11.0
    sweep = (360.0 - segments * gap) / segments
    start = -90 - sweep / 2
    for i in range(segments):
        a0 = start + i * (sweep + gap)
        rd.arc(
            (cx - ring_r, cy - ring_r, cx + ring_r, cy + ring_r),
            a0,
            a0 + sweep,
            fill=(24, 230, 197, 15),
            width=18 * SS,
        )
    img.alpha_composite(ring)

    # Real app icon (512 px store asset), not a redrawn approximation.
    tile = 206 * SS
    tx, ty = 64 * SS, (H - tile) // 2
    paste_icon_tile(img, tx, ty, tile, int(tile * 0.17))

    x = tx + tile + 46 * SS
    d = ImageDraw.Draw(img)

    # Eyebrow, letter-spaced by hand (PIL has no tracking control).
    ex, ey = x, 94 * SS
    ef = font(14 * SS, bold=True)
    for ch in "ANDROID TV FILE SHARING":
        d.text((ex, ey), ch, font=ef, fill=TEAL)
        ex += ef.getlength(ch) + (3.6 * SS if ch != " " else 1.0 * SS)

    d.text((x, 116 * SS), "LocalSend Plus", font=font(62 * SS, bold=True), fill=WHITE)
    d.text(
        (x, 200 * SS),
        "File sharing for Android TV",
        font=font(24 * SS),
        fill=(190, 206, 204),
    )

    # Benefit rows with small teal check tiles (drawn on their own layer so the
    # translucent fill blends with the background instead of flattening).
    rows = [
        "Works with LocalSend v2 on any device",
        "Transfers stay on your Wi-Fi",
        "No account, no ads, no cloud",
    ]
    row_f = font(21 * SS)
    box = 20 * SS
    check_layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    cd = ImageDraw.Draw(check_layer)
    for i, text in enumerate(rows):
        ry = (268 + i * 52) * SS
        cd.rounded_rectangle(
            (x, ry + 2 * SS, x + box, ry + 2 * SS + box),
            6 * SS,
            fill=(24, 230, 197, 32),
            outline=(24, 230, 197, 110),
            width=max(1, SS),
        )
        cd.line(
            [
                (x + 5 * SS, ry + 12 * SS),
                (x + 9 * SS, ry + 16 * SS),
                (x + 16 * SS, ry + 8 * SS),
            ],
            fill=TEAL,
            width=int(2.4 * SS),
            joint="curve",
        )
        d.text((x + 32 * SS, ry), text, font=row_f, fill=(214, 226, 224))
    img.alpha_composite(check_layer)

    img.convert("RGB").resize((1024, 500), Image.LANCZOS).save(
        OUT / "feature-graphic-1024x500.png", optimize=True
    )
    print("feature graphic")


def build_tv_banner() -> None:
    """Compose the TV listing banner from the existing icon and wordmark."""
    width, height = 1280, 720
    banner = Image.new("RGB", (width * SS, height * SS), "#131918")
    draw = ImageDraw.Draw(banner)
    draw.rectangle((0, 0, 360 * SS - 1, height * SS), fill="#152923")

    icon_size = 192 * SS
    with Image.open(OUT / "brand" / "app-icon-512.png") as source:
        icon = source.convert("RGBA").resize((icon_size, icon_size), Image.LANCZOS)
    mask = Image.new("L", icon.size)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, icon_size - 1, icon_size - 1), radius=38 * SS, fill=255)
    banner.paste(icon, (84 * SS, 264 * SS), mask)

    draw.text(
        (436 * SS, 329 * SS), "LocalSend Plus", anchor="ls",
        font=font(86 * SS, bold=True), fill="#F4F8F6",
    )
    draw.text(
        (440 * SS, 404 * SS), "Wi-Fi file sharing for Android TV", anchor="ls",
        font=font(37 * SS), fill="#B9CAC4",
    )

    listing = banner.resize((width, height), Image.LANCZOS)
    listing.save(OUT / "tv-banner-1280x720.png", optimize=True)
    listing.resize((320, 180), Image.LANCZOS).save(OUT / "tv-banner-320x180-preview.png", optimize=True)
    refresh = OUT / "store-refresh"
    if refresh.is_dir():
        listing.save(refresh / "tv-banner-1280x720.png", optimize=True)
    print("tv banner 1280x720")


def verify_icon() -> None:
    icon = Image.open(OUT / "brand" / "app-icon-512.png")
    assert icon.size == (512, 512), f"icon must be 512x512, got {icon.size}"
    if icon.mode == "RGBA" and icon.getchannel("A").getextrema()[0] < 255:
        print("warning: app icon has transparent pixels; Play requires an opaque 512x512 icon")
    print("icon ok", icon.size, icon.mode)


if __name__ == "__main__":
    SHOTS.mkdir(parents=True, exist_ok=True)
    build_screenshots()
    build_feature_graphic()
    build_tv_banner()
    verify_icon()
