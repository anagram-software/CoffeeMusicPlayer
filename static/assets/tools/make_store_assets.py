#!/usr/bin/env python3
"""Builds the Play Store graphics in static/assets from raw app screenshots (taken on an emulator
with the made-up library from make_library.py) and the app icon.

    python3 make_store_assets.py RAW_DIR ICON_512_PNG COVERS_DIR
Writes static/assets/{icon-512.png, feature-graphic.png, phone-N-*.png}. Needs rsvg-convert, magick.
"""
import base64, os, subprocess, sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
FONT = "Adwaita Sans"
W, H = 1080, 1920  # 9:16


def b64(path):
    return "data:image/png;base64," + base64.b64encode(open(path, "rb").read()).decode()


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;")


def render(svg, out, w, h):
    tmp = out + ".svg"
    open(tmp, "w").write(svg)
    subprocess.run(["rsvg-convert", "-w", str(w), "-h", str(h), tmp, "-o", out], check=True)
    os.remove(tmp)
    # Opaque RGB PNG (Play rejects nothing here, but keeps files small and predictable).
    subprocess.run(["magick", out, "-background", "black", "-alpha", "remove", "-alpha", "off", "-strip", out], check=True)


def caption(title, subtitle, y=150):
    return (f'<text x="{W/2}" y="{y}" text-anchor="middle" font-family="{FONT}" font-weight="800" font-size="64" fill="#fff">{esc(title)}</text>'
            f'<text x="{W/2}" y="{y+70}" text-anchor="middle" font-family="{FONT}" font-weight="500" font-size="36" fill="#ffffffcc">{esc(subtitle)}</text>')


def background(c1, c2, accent):
    return (f'<defs><linearGradient id="bg" x1="0" y1="0" x2="0.4" y2="1"><stop offset="0" stop-color="{c1}"/><stop offset="1" stop-color="{c2}"/></linearGradient>'
            f'<radialGradient id="glow" cx=".5" cy=".62" r=".6"><stop offset="0" stop-color="{accent}" stop-opacity=".45"/><stop offset="1" stop-color="{accent}" stop-opacity="0"/></radialGradient>'
            '<filter id="shadow" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur in="SourceAlpha" stdDeviation="28"/>'
            '<feOffset dy="24"/><feComponentTransfer><feFuncA type="linear" slope=".55"/></feComponentTransfer><feMerge><feMergeNode/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
            '<clipPath id="screen"><rect x="0" y="0" width="100%" height="100%" rx="0"/></clipPath></defs>'
            f'<rect width="{W}" height="{H}" fill="url(#bg)"/><rect width="{W}" height="{H}" fill="url(#glow)"/>')


def phone(shot, top=330, height=1520):
    """The screenshot in a slim dark phone frame, centred below the caption."""
    sw, sh = 1080, 2400
    h = height
    w = h * sw / sh
    bezel = 14
    x = (W - w) / 2
    r = 58
    return (f'<g filter="url(#shadow)"><rect x="{x-bezel}" y="{top-bezel}" width="{w+2*bezel}" height="{h+2*bezel}" rx="{r+bezel}" fill="#0b0b0d"/>'
            f'<rect x="{x-bezel}" y="{top-bezel}" width="{w+2*bezel}" height="{h+2*bezel}" rx="{r+bezel}" fill="none" stroke="#ffffff22" stroke-width="2"/></g>'
            f'<clipPath id="round"><rect x="{x}" y="{top}" width="{w}" height="{h}" rx="{r}"/></clipPath>'
            f'<image href="{b64(shot)}" x="{x}" y="{top}" width="{w}" height="{h}" clip-path="url(#round)" preserveAspectRatio="xMidYMid slice"/>')


def screenshot(n, name, shot, title, subtitle, c1, c2, accent):
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">'
           + background(c1, c2, accent) + caption(title, subtitle) + phone(shot) + '</svg>')
    render(svg, os.path.join(OUT, f"phone-{n}-{name}.png"), W, H)


def widget_shot(n, widget, title, subtitle):
    """The widget large on a wallpaper-like backdrop (no launcher icons from other apps)."""
    ww = 980
    wh = ww * 614 / 944
    x, y = (W - ww) / 2, 760
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">'
           + background("#3A1C17", "#120A09", "#C8553D") + caption(title, subtitle)
           + f'<circle cx="160" cy="1500" r="380" fill="#C8553D" opacity=".18"/><circle cx="960" cy="560" r="300" fill="#F28F3B" opacity=".12"/>'
           + f'<clipPath id="w"><rect x="{x}" y="{y}" width="{ww}" height="{wh}" rx="56"/></clipPath>'
           + f'<g filter="url(#shadow)"><rect x="{x}" y="{y}" width="{ww}" height="{wh}" rx="56" fill="#000"/></g>'
           + f'<image href="{b64(widget)}" x="{x}" y="{y}" width="{ww}" height="{wh}" clip-path="url(#w)" preserveAspectRatio="xMidYMid slice"/>'
           + '</svg>')
    render(svg, os.path.join(OUT, f"phone-{n}-widget.png"), W, H)


def feature_graphic(icon, covers):
    """1024 x 500: the icon, name and tagline on the left, a fan of album covers on the right."""
    cov = sorted(os.path.join(covers, f) for f in os.listdir(covers) if f.endswith(".png"))
    pick = [cov[i] for i in (1, 4, 2, 6) if i < len(cov)]
    cards = ""
    for i, c in enumerate(pick):
        angle = -12 + i * 8
        size = 168
        cx, cy = 652 + i * 56, 150 + abs(i - 1.5) * 14
        cards += (f'<g transform="rotate({angle} {cx + size/2} {cy + size + 90})" filter="url(#shadow)">'
                  f'<clipPath id="c{i}"><rect x="{cx}" y="{cy}" width="{size}" height="{size}" rx="22"/></clipPath>'
                  f'<image href="{b64(c)}" x="{cx}" y="{cy}" width="{size}" height="{size}" clip-path="url(#c{i})"/></g>')
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="500" viewBox="0 0 1024 500">'
           '<defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#0D2A6B"/><stop offset=".55" stop-color="#1446C4"/><stop offset="1" stop-color="#3A7BFF"/></linearGradient>'
           '<radialGradient id="glow" cx=".78" cy=".5" r=".5"><stop offset="0" stop-color="#8FD3FF" stop-opacity=".45"/><stop offset="1" stop-color="#8FD3FF" stop-opacity="0"/></radialGradient>'
           '<filter id="shadow" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur in="SourceAlpha" stdDeviation="12"/><feOffset dy="10"/>'
           '<feComponentTransfer><feFuncA type="linear" slope=".45"/></feComponentTransfer><feMerge><feMergeNode/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
           '<clipPath id="ic"><rect x="64" y="96" width="132" height="132" rx="34"/></clipPath></defs>'
           '<rect width="1024" height="500" fill="url(#bg)"/><rect width="1024" height="500" fill="url(#glow)"/>'
           + cards
           + f'<g filter="url(#shadow)"><rect x="64" y="96" width="132" height="132" rx="34" fill="#fff"/></g><image href="{b64(icon)}" x="64" y="96" width="132" height="132" clip-path="url(#ic)"/>'
           + f'<text x="64" y="310" font-family="{FONT}" font-weight="800" font-size="52" fill="#fff">Coffee Music Player</text>'
           + f'<text x="66" y="362" font-family="{FONT}" font-weight="500" font-size="28" fill="#ffffffd9">Your server or your device.</text>'
           + f'<text x="66" y="400" font-family="{FONT}" font-weight="500" font-size="28" fill="#ffffffd9">Offline, synced lyrics, stats.</text>'
           + '</svg>')
    render(svg, os.path.join(OUT, "feature-graphic.png"), 1024, 500)


def main(raw, icon, covers):
    os.makedirs(OUT, exist_ok=True)
    subprocess.run(["magick", icon, "-resize", "512x512", "-define", "png:color-type=6", os.path.join(OUT, "icon-512.png")], check=True)
    feature_graphic(icon, covers)
    r = lambda f: os.path.join(raw, f)
    screenshot(1, "home", r("01_home.png"), "Your music, front and centre", "Recently played, playlists and new arrivals", "#5A1414", "#140808", "#FF5252")
    screenshot(2, "player", r("02_player.png"), "Every song, its own colours", "The player follows the artwork", "#6E2E20", "#1E0F0B", "#E07A5F")
    screenshot(3, "albums", r("04_albums.png"), "Your whole library", "Albums, artists, songs and genres", "#0F2C66", "#070F22", "#448AFF")
    screenshot(4, "album", r("05_album.png"), "Albums that look the part", "Pages tinted by their cover", "#0A1F4D", "#05091A", "#F15BB5")
    screenshot(5, "library", r("03_library.png"), "Your server or your device", "Navidrome, Subsonic, or music on your phone", "#0E3150", "#060E18", "#00B4D8")
    screenshot(6, "story", r("06_story.png"), "Share what you're playing", "Story images for Instagram and WhatsApp", "#5C2A1E", "#160B08", "#F28F3B")
    widget_shot(7, r("07_widget.png"), "Music on your home screen", "Artwork, progress and controls")


if __name__ == "__main__":
    main(*sys.argv[1:4])
