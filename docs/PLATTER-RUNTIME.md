# Platter Compatibility Runtime

Groove-noon now has a standalone `:platter-runtime` Android library module. It interprets the upstream declarative `platter-theme/0` JSON manifest; it does **not** execute GNOME Shell JavaScript, Python screenlets, or arbitrary theme code.

## Runtime boundary

- `PlatterThemeRuntime.load(folder)` parses and validates a theme manifest and returns a neutral model plus a compatibility report.
- `PlatterCanvasView` is the first Android Canvas backend.
- `PlatterActionSink` keeps media actions outside the theme package.
- Theme assets are resolved canonically beneath the theme directory. The runtime never loads executable content from a theme.

## Current support

The Canvas backend supports the common image, artwork placeholder, text, button, seekbar, and rating layer types. PNG/JPEG/WebP raster assets are decoded through Android BitmapFactory. Text bindings currently include title, artist, album, position, and length. Button actions include previous, next, and play/pause.

The report flags SVG layers/button states as partial because an SVG renderer is not yet integrated. Fonts currently use Android system fallbacks; advanced masks, blend modes, scrolling text, hover/pressed visuals, animation timelines, and all legacy layout semantics are not yet implemented. Unknown layer types are reported rather than executed.

## Import and rights

Theme ZIP import remains user initiated and local. No upstream theme artwork is bundled by this module. Keep per-theme attribution and redistribution review separate from technical compatibility; successful parsing is not a license grant.

## Next milestones

1. Replace the in-memory ZIP importer with bounded streaming extraction and atomic installs.
2. Add SVG support and exact state/overflow/font behavior.
3. Add fixture-based compatibility tests against representative upstream manifests.
4. Wire the runtime Canvas view into Groove-noon's theme surface and expose per-theme compatibility reports.
