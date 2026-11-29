# Play Store graphics

| File | Play Console field | Size |
|---|---|---|
| `icon-512.png` | App icon | 512 × 512, 32-bit PNG |
| `feature-graphic.png` | Feature graphic | 1024 × 500 |
| `phone-1-home.png` … `phone-7-widget.png` | Phone screenshots, in this order | 1080 × 1920 (9:16) |

The screenshots are of the real app, taken on an emulator, with a **made-up library**: invented
artists, albums and song titles, silent audio, and abstract cover art drawn by
`tools/make_library.py`. No real music or artwork appears, so there are no rights issues.
The icon is `play-store-512.png` from the MusicIcon-Android set.

## Regenerating

1. `python3 tools/make_library.py LIBRARY_DIR` writes 50 silent, tagged MP3s with covers.
2. On an emulator (not a personal phone): install the app, push the files to
   `/sdcard/Music/StoreDemo`, rescan media, choose "Use music on this device only", turn on the
   status bar demo mode, and take screenshots (`adb exec-out screencap -p`). The Home rows need play
   history, favorites and playlists; they were added straight into the app's database.
3. `python3 tools/make_store_assets.py RAW_DIR ICON_512 LIBRARY_DIR/.covers` frames the
   screenshots with captions and draws the feature graphic into this folder. It expects the raw
   files `01_home`, `02_player`, `03_library`, `04_albums`, `05_album`, `06_story` and `07_widget`.

Needs ffmpeg, rsvg-convert, ImageMagick and the Adwaita Sans font.
