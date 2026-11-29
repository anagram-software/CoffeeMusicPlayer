#!/usr/bin/env python3
"""Generates a made-up music library for store screenshots: silent MP3s with tags and original,
procedurally drawn cover art (no real artists, songs or artwork).

    python3 make_library.py OUT_DIR        # then: adb push OUT_DIR/. /sdcard/Music/StoreDemo
Needs ffmpeg and rsvg-convert.
"""
import os, random, subprocess, sys

ALBUMS = [
    # artist, album, year, genre, palette (background stops + accents), songs (title, seconds)
    ("Juniper Coast", "Low Tide Letters", 2024, "Indie", ["#0F4C5C", "#5FA8A0", "#F2C57C", "#E36414"],
     [("Harbour Lights", 214), ("Paper Boats", 188), ("Salt in the Air", 241), ("Low Tide Letters", 203), ("Lighthouse Keeper", 256)]),
    ("The Paper Lanterns", "Neon Orchard", 2023, "Synthpop", ["#240046", "#7B2CBF", "#FF5D8F", "#FFD166"],
     [("Neon Orchard", 222), ("Midnight Arcade", 197), ("Glow Stick Summer", 234), ("Cassette Hearts", 209)]),
    ("Mara Voss", "Slow Bloom", 2025, "Soul", ["#5C2A1E", "#C8553D", "#F28F3B", "#FFD5C2"],
     [("Slow Bloom", 245), ("Honey & Rust", 219), ("Sunday Light", 263), ("Gold Thread", 230), ("Stay a While", 251)]),
    ("Hollow Pines", "Northbound", 2022, "Folk", ["#1B3A2F", "#3E7C59", "#A7C4A0", "#EDE6D6"],
     [("Northbound", 236), ("Woodsmoke", 201), ("River Stones", 248), ("Lantern Road", 222)]),
    ("Kito & The Static", "Afterglow FM", 2024, "Electronic", ["#03045E", "#0077B6", "#00F5D4", "#F15BB5"],
     [("Afterglow FM", 258), ("Signal Lost", 204), ("Night Drive 88", 271), ("Pulse Width", 233), ("Static Bloom", 246)]),
    ("Ilse Moreau", "Velvet Hours", 2021, "Jazz", ["#1A1423", "#3D314A", "#C9A227", "#E6D5B8"],
     [("Velvet Hours", 287), ("Blue Lamp", 262), ("Late Train", 301), ("Smoke Rings", 254)]),
    ("Daybreak Signal", "Satellite Hearts", 2025, "Pop", ["#FF7B54", "#FFB26B", "#FFD56F", "#5F0F40"],
     [("Satellite Hearts", 199), ("Orbit", 213), ("Polaroid Sky", 188), ("Gravity Games", 207), ("Weightless", 224)]),
    ("Rowan Quill", "Cedar & Smoke", 2023, "Acoustic", ["#3B2C24", "#8C5E3C", "#D9A066", "#F4E9D8"],
     [("Cedar & Smoke", 228), ("Porch Song", 196), ("Kindling", 243), ("Old Roads", 219)]),
    ("Lumen Drift", "Glass Garden", 2024, "Ambient", ["#E0F2F1", "#80CBC4", "#4DB6AC", "#00695C"],
     [("Glass Garden", 312), ("Morning Fog", 284), ("Still Water", 297)]),
    ("Vera Calder", "Wild Static", 2025, "Rock", ["#111111", "#D00000", "#FFBA08", "#F8F9FA"],
     [("Wild Static", 214), ("Fuse", 187), ("Concrete Bloom", 232), ("Thunder Sleeps", 249)]),
    ("Okapi Moon", "Tropic of Nowhere", 2022, "Funk", ["#004E64", "#25A18E", "#7AE582", "#FFB703"],
     [("Tropic of Nowhere", 238), ("Coconut Radio", 205), ("Palm Reader", 226)]),
    ("Sol Arden", "Paper Cities", 2023, "Electronic", ["#2B2D42", "#8D99AE", "#EF233C", "#EDF2F4"],
     [("Paper Cities", 247), ("Skyline Hum", 231), ("Metro Lines", 218), ("Rooftop", 254)]),
]


def cover_svg(seed, palette):
    """An original abstract cover: a gradient field, soft glowing blobs and a bold geometric motif."""
    r = random.Random(seed)
    a, b, c, d = palette
    motif = r.choice(["circle", "arc", "stripes", "triangle", "rings"])
    blobs = "".join(
        f'<circle cx="{r.randint(0,1000)}" cy="{r.randint(0,1000)}" r="{r.randint(180,420)}" fill="{r.choice([b,c,d])}" opacity="{r.uniform(.35,.7):.2f}" filter="url(#blur)"/>'
        for _ in range(4))
    if motif == "circle":
        m = f'<circle cx="{r.randint(380,620)}" cy="{r.randint(380,620)}" r="{r.randint(170,260)}" fill="{d}"/>'
    elif motif == "arc":
        m = f'<path d="M150,760 A350,350 0 0 1 850,760" fill="none" stroke="{d}" stroke-width="70" stroke-linecap="round"/>'
    elif motif == "stripes":
        m = "".join(f'<rect x="0" y="{560+i*70}" width="1000" height="34" fill="{d}" opacity="{1-i*.18:.2f}"/>' for i in range(5))
    elif motif == "triangle":
        m = f'<polygon points="500,190 830,780 170,780" fill="none" stroke="{d}" stroke-width="44" stroke-linejoin="round"/>'
    else:
        m = "".join(f'<circle cx="500" cy="500" r="{90+i*85}" fill="none" stroke="{d}" stroke-width="16" opacity="{1-i*.17:.2f}"/>' for i in range(5))
    grain = '<filter id="grain"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="2"/><feColorMatrix values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 .12 0"/></filter>'
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="1000" height="1000" viewBox="0 0 1000 1000">
<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient>
<filter id="blur" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="90"/></filter>{grain}</defs>
<rect width="1000" height="1000" fill="url(#g)"/>{blobs}{m}<rect width="1000" height="1000" filter="url(#grain)"/></svg>'''


def main(out):
    os.makedirs(out, exist_ok=True)
    work = os.path.join(out, ".covers")
    os.makedirs(work, exist_ok=True)
    for n, (artist, album, year, genre, palette, songs) in enumerate(ALBUMS):
        svg, jpg = os.path.join(work, f"{n}.svg"), os.path.join(work, f"{n}.jpg")
        with open(svg, "w") as f:
            f.write(cover_svg(album, palette))
        png = os.path.join(work, f"{n}.png")
        subprocess.run(["rsvg-convert", "-w", "800", "-h", "800", svg, "-o", png], check=True)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", png, "-q:v", "3", jpg], check=True)
        for track, (title, seconds) in enumerate(songs, 1):
            name = os.path.join(out, f"{artist} - {album} - {track:02d} {title}.mp3".replace("/", "-"))
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y",
                            "-f", "lavfi", "-t", str(seconds), "-i", "anullsrc=r=22050:cl=mono", "-i", jpg,
                            "-map", "0:a", "-map", "1:v", "-c:a", "libmp3lame", "-b:a", "16k", "-c:v", "copy",
                            "-id3v2_version", "3", "-disposition:v", "attached_pic",
                            "-metadata", f"title={title}", "-metadata", f"artist={artist}", "-metadata", f"album_artist={artist}",
                            "-metadata", f"album={album}", "-metadata", f"date={year}", "-metadata", f"genre={genre}",
                            "-metadata", f"track={track}/{len(songs)}",
                            "-metadata:s:v", "title=Album cover", "-metadata:s:v", "comment=Cover (front)", name], check=True)
    print(f"{sum(len(a[5]) for a in ALBUMS)} songs in {len(ALBUMS)} albums written to {out}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "library")
