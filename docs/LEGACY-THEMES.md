# Importing the original 82 Platter themes

Groove-noon reads the upstream `platter-theme/0` JSON format and imports themes locally. It does not copy the upstream artwork into this repository or APK.

## Get the source theme pack

1. Open the upstream Platter repository: https://github.com/sandbranch/platter-gnome-shell-extension
2. Use **Code → Download ZIP**. Use the source archive, not the compiled `.shell-extension.zip` release package.
3. In Groove-noon, choose **Import theme ZIP** and select the downloaded archive.
4. The importer scans the archive for every `theme.json`, validates its format and canvas, and imports each theme folder it finds. Open **Themes** to select one.

The current upstream source tree contains 82 theme directories in `extension/themes`. This count can change as upstream changes.

## Compatibility notes

The Android renderer maps the common Platter layer types (image, artwork, text, button, seekbar and rating) to native Android UI. CoverGloobus/NowPlaying themes can differ in masks, blend effects, font availability, unusual SVGs and legacy layout assumptions. A theme may import successfully while still needing visual refinement on Android. Groove-noon always keeps its own default player as a fallback.

## Rights and attribution

The upstream extension's source code is GPL-2.0-or-later. Its README and `docs/credits.md` state that theme artwork remains each creator's own work and has separate terms; the upstream maintainers only include themes after obtaining permission to share and modify them. This app therefore does not automatically redistribute the 82 artwork folders. Importing the upstream source archive is a user-initiated local import. Theme attribution is read from each theme's manifest and shown in the library.

Upstream sources:
- https://github.com/sandbranch/platter-gnome-shell-extension
- https://github.com/sandbranch/platter-gnome-shell-extension/blob/main/docs/credits.md
- https://github.com/sandbranch/platter-gnome-shell-extension/blob/main/LICENSE
