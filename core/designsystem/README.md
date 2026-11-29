# Velvet Design System (`:core:designsystem`)

The visual foundation for **Velvet**: a monochrome **Liquid Glass** system built with Jetpack Compose and Material 3. Feature modules consume only the tokens and components exposed here rather than hardcoding colors, fonts, spacing, corner radii, or motion specs.

## Theme

Wrap UI content in `AuralisTheme` (`ThemeMode.Dark` by default, with `ThemeMode.Light` and `ThemeMode.System` supported).

```kotlin
AuralisTheme(themeMode = ThemeMode.Dark) {
    Text(
        text = "Velvet",
        style = AuralisTheme.typography.wordmark,
        color = AuralisTheme.colors.contentPrimary,
    )
}
```

## Design Tokens

| Token Set | Accessor | Notes |
| --- | --- | --- |
| Colors | `AuralisTheme.colors` | Role-based monochrome palette (`contentPrimary`, `surfaceGlass`, `borderSubtle`, `scrim`, etc.) where album artwork provides the primary color accent. |
| Typography | `AuralisTheme.typography` | `Space Grotesk` for display headings (`wordmark`, `screenTitle`, `nowPlayingTitle`, `sectionTitle`) and `Inter` for UI copy and tabular timestamps. |
| Shapes | `AuralisTheme.shapes` | `small`, `medium`, `large`, `extraLarge`, and `capsule`. |
| Spacing | `AuralisTheme.spacing` | 4dp grid (`xxs` through `xxxl`) plus `screenGutter`. |
| Motion | `AuralisTheme.motion` | Springs and transitions respecting the system reduced-motion setting. |

## Bundled Fonts

Both display and UI typefaces are bundled as variable fonts under `res/font` (SIL Open Font License 1.1) so Velvet works offline without relying on Downloadable Fonts.

## Core Components

| Component | Purpose |
| --- | --- |
| `GlassLayers(overlay) { content }` | Stacks floating Liquid Glass overlays above scrollable backdrops. |
| `GlassSurface` / `GlassCard` | Frosted, rim-lit glass containers with crisp fallback fills on older Android versions. |
| `GlassButton` / `GlassIconButton` | Tactile capsule and circular glass controls with `pressScale` feedback. |
| `GlassSearchBar` | Expanding/collapsing glass search input with a floating clear button. |
| `GlassNavigationBar` | Floating bottom navigation pill with glass lens selection indicator. |
| `GlassMiniPlayer` | Floating mini player bar with artwork, track metadata, controls, and progress indicator. |
| `AmbientArtwork` | Dynamic ambient backdrop derived smoothly from album artwork. |
| `LocalBottomChromePadding` | CompositionLocal providing bottom clearance for floating chrome. |
