# Platter Compatibility Runtime

Groove-noon includes a standalone `:platter-runtime` Android library. It interprets the upstream declarative `platter-theme/0` JSON format; it does **not** execute GNOME Shell JavaScript, Python screenlets, or arbitrary theme code.

## Runtime boundary

- `PlatterThemeRuntime.load(folder)` validates the manifest and produces a neutral model plus a compatibility report.
- `PlatterCanvasView` renders the model with Android Canvas.
- `PlatterActionSink` routes theme controls to the app's media-session adapter.
- Theme assets are resolved canonically beneath the selected theme directory.
- SVG assets are rendered with AndroidSVG. Raster PNG/JPEG/WebP assets use Android BitmapFactory.

## Implemented rendering

- Images and SVG images, opacity, rotation, rounded clipping.
- Artwork placeholder layer (real media artwork hookup is a follow-up).
- Text bindings for title, artist, album, genre, track, year, player, position and length.
- Text alignment, vertical alignment, font weight/style fallback, color, shadow and clipping/ellipsizing.
- Playback buttons with default/playing/pressed image states.
- Horizontal/vertical seekbars, fill and thumb assets, touch seeking.
- Horizontal/vertical rating stars.
- Per-layer `visible` playing/stopped state.

## Compatibility report / known gaps

The runtime reports unknown layer types, malformed geometry and missing assets. It currently marks reflection, image masks, scrolling text and hover states as partial. Theme fonts are not yet loaded from WOFF/WOFF2/TTF assets; named fonts currently fall back to Android system fonts. Artwork is still a placeholder until media artwork is wired through the app adapter. Exact GNOME/legacy blend and reflection semantics are not claimed.

A manifest parsing successfully does not mean every visual feature is supported. Check each theme's compatibility report before calling it fully compatible.

## Import and rights

Theme ZIP import remains user initiated and local. No upstream theme artwork is bundled by this module. Keep per-theme attribution and redistribution review separate from technical compatibility; successful parsing is not a license grant.

## Next milestones

1. Replace the in-memory ZIP importer with bounded streaming extraction and atomic installs.
2. Wire actual album-art bitmaps and metadata into the artwork layer.
3. Add theme font loading for supported Android font formats and improve text overflow.
4. Build fixture-based compatibility tests and test representative upstream theme packs.
5. Add proper mask/reflection semantics and hover interaction where the Android UI can expose them.
