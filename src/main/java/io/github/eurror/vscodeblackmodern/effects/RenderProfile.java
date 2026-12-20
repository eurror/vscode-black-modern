package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.PowerSaveMode;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.options.Scheme;
import io.github.eurror.vscodeblackmodern.effects.palette.SemanticPalette;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import org.jetbrains.annotations.Nullable;

record RenderProfile(
    boolean glowActive,
    boolean gradientActive,
    int glowRadius,
    float glowOpacity,
    int hueShift,
    @Nullable String christmasPreset,
    @Nullable SemanticPalette palette) {

  static RenderProfile forEditor(Editor editor, EffectsSettings settings) {
    String name = Scheme.getBaseName(editor.getColorsScheme().getName());
    return resolve(name, settings.getState(), PowerSaveMode.isEnabled());
  }

  static RenderProfile resolve(String scheme, EffectsSettings.Values values, boolean powerSave) {
    SemanticPalette palette =
        switch (scheme) {
          case EffectsSettings.RAINY_NOIR_SCHEME -> SemanticPalette.RAINY_NOIR;
          case EffectsSettings.NEON_OVERDRIVE_SCHEME -> SemanticPalette.NEON_OVERDRIVE;
          default -> null;
        };
    boolean christmas = EffectsSettings.CHRISTMAS_NIGHT_SCHEME.equals(scheme);
    boolean fixedColors = palette != null || christmas;
    boolean enabled =
        !powerSave
            && (values.allSchemes
                || fixedColors
                || EffectsSettings.CYBERPUNK_SCHEME.equals(scheme));
    return new RenderProfile(
        enabled && values.glowEnabled && (palette != null || values.glowOpacity > 0),
        enabled && values.gradientEnabled && (fixedColors || values.gradientHueShift != 0),
        palette == null ? values.glowRadius : EffectsSettings.MAX_RADIUS,
        fixedColors ? 1f : values.glowOpacity / 100f,
        values.gradientHueShift,
        christmas ? values.gradientPreset : null,
        palette);
  }

  int glowPadding() {
    return GlowAtlas.padding(glowRadius);
  }
}
