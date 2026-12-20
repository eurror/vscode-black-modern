# VSCode Black Modern

An IntelliJ IDEA theme plugin with dark Islands UI themes and bundled editor color schemes.

## Rainy Noir

Rainy Noir pairs a near-black editor (`#0F1113`) with subdued gray syntax colors, a muted UI accent, and restrained token effects. Keywords, functions, types, numbers, and strings have fixed semantic gradients; selective glow is limited to keywords and functions. Error glow and the Neon Sign gradient are restricted to ranges carrying IntelliJ semantic error diagnostics. Warning diagnostics retain their wavy underline and do not receive glow or a gradient.

The Rainy Noir theme provider is available in the IDE's Appearance & Behavior → Appearance theme selector. The `VSCode Editor Effects` settings control the global effects toggle. Rainy Noir uses its specified gradient stops and RGBA glow values; the Christmas Night preset selector controls its gradients.

## Neon Overdrive

Neon Overdrive is a cyberpunk dark theme built around a magenta, cyan, toxic green, acid yellow, and violet palette. It uses `#0D0B1A` as the editor background and `#090714` for panels and toolbars. Keywords use the Synthwave gradient, functions use Ice Hack, constants use Toxic, strings use Voltage, and classes/types use Plasma.

Fixed RGBA glow is applied to keywords, functions, strings, constants, types, and semantic errors. Plain text, comments, line numbers, parameters, numbers, and annotations remain without glow. Warning diagnostics keep only their wavy amber underline.

The theme provider is registered as **Neon Overdrive** in the IDE Appearance theme selector and bundles the matching editor color scheme.

## Other themes

Christmas Night retains its token-specific preset gradients and glow. Effects remain opt-in for other editor color schemes through the existing “apply to every scheme” setting.

## Source structure

The `effects` package manages editor rendering and diagnostics; `effects.palette` contains the Rainy Noir and Neon Overdrive palettes. `settings` owns persistent settings and their UI, while `integration` connects the editor lifecycle to the plugin.

The build uses Lombok annotation processing; import the Gradle project in IntelliJ IDEA to configure it.

## Screenshot

No screenshot is included in this repository. The available desktop capture path could not retrieve a screen image, so no genuine Rainy Noir IDE capture was available for this change. Only an actual IDE capture should be added here; generated or illustrative mockups are not screenshots of the running theme.

Licensed under the BSD 2-Clause License; see `LICENSE.md`.
