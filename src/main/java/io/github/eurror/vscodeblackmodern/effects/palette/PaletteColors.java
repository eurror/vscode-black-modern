package io.github.eurror.vscodeblackmodern.effects.palette;

import com.intellij.ui.JBColor;
import java.awt.Color;
import java.util.Arrays;
import java.util.List;

public final class PaletteColors {
  private PaletteColors() {}

  public static Color rgba(int rgb, int alpha) {
    if (alpha == 255) return new JBColor(rgb, rgb);
    int argb = (rgb & 0xFFFFFF) | (alpha << 24);
    return new JBColor(new Color(argb, true), new Color(argb, true));
  }

  public static List<Color> stops(int... colors) {
    return Arrays.stream(colors).mapToObj(rgb -> rgba(rgb, 255)).toList();
  }

  public static Color alignGlow(Color glow, List<Color> stops) {
    if (glow == null || stops == null) return glow;
    return rgba(stops.getFirst().getRGB(), glow.getAlpha());
  }
}
