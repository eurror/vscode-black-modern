package io.github.eurror.vscodeblackmodern.effects.palette;

import com.intellij.ui.JBColor;
import java.awt.Color;
import java.util.List;

final class PaletteEffects {
  private PaletteEffects() {}

  static Color glowColor(Color color, List<Color> stops) {
    if (color == null || stops == null) return color;
    Color first = stops.getFirst();
    return new JBColor(
        new Color(first.getRed(), first.getGreen(), first.getBlue(), color.getAlpha()),
        new Color(first.getRed(), first.getGreen(), first.getBlue(), color.getAlpha()));
  }
}
