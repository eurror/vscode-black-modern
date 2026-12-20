package io.github.eurror.vscodeblackmodern.effects.palette;

import com.intellij.ui.JBColor;
import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class NeonOverdriveEffects {
  private static final Map<TokenSemantic, List<Color>> GRADIENTS =
      Map.of(
          TokenSemantic.KEYWORD, colors(0xFF2E97, 0xFF8A3D),
          TokenSemantic.FUNCTION, colors(0x00E5FF, 0xB48CFF),
          TokenSemantic.CONSTANT, colors(0x39FF88, 0xFCEE0A),
          TokenSemantic.STRING, colors(0xFCEE0A, 0xFF9E40),
          TokenSemantic.TYPE, colors(0xC77DFF, 0xFF5CC8));

  private static final Map<Integer, TokenSemantic> COLORS = colorsBySemantic();

  private static final Map<TokenSemantic, Color> GLOWS =
      Map.of(
          TokenSemantic.KEYWORD,
              new JBColor(new Color(0xFF, 0x2E, 0x97, 0xB3), new Color(0xFF, 0x2E, 0x97, 0xB3)),
          TokenSemantic.FUNCTION,
              new JBColor(new Color(0x00, 0xE5, 0xFF, 0x99), new Color(0x00, 0xE5, 0xFF, 0x99)),
          TokenSemantic.STRING,
              new JBColor(new Color(0xFC, 0xEE, 0x0A, 0x66), new Color(0xFC, 0xEE, 0x0A, 0x66)),
          TokenSemantic.CONSTANT,
              new JBColor(new Color(0x39, 0xFF, 0x88, 0x80), new Color(0x39, 0xFF, 0x88, 0x80)),
          TokenSemantic.TYPE,
              new JBColor(new Color(0xC7, 0x7D, 0xFF, 0x80), new Color(0xC7, 0x7D, 0xFF, 0x80)),
          TokenSemantic.ERROR,
              new JBColor(new Color(0xFF, 0x3B, 0x3B, 0xB3), new Color(0xFF, 0x3B, 0x3B, 0xB3)));

  private NeonOverdriveEffects() {}

  public static List<Color> stopsFor(TokenSemantic semantic) {
    return semantic == null ? null : GRADIENTS.get(semantic);
  }

  public static TokenSemantic semanticForColor(Color color) {
    return color == null ? null : COLORS.get(color.getRGB() & 0xFFFFFF);
  }

  static Color glowColor(TokenSemantic semantic) {
    return semantic == null ? null : GLOWS.get(semantic);
  }

  public static Color glowColor(TokenSemantic semantic, boolean gradientActive) {
    return PaletteEffects.glowColor(
        glowColor(semantic), gradientActive ? stopsFor(semantic) : null);
  }

  public static int glowRadius(TokenSemantic semantic) {
    if (semantic == null) return 0;
    return switch (semantic) {
      case KEYWORD, FUNCTION, STRING, CONSTANT, TYPE, ERROR -> 12;
      default -> 0;
    };
  }

  private static List<Color> colors(int first, int second) {
    return List.of(
        new JBColor(new Color(first), new Color(first)),
        new JBColor(new Color(second), new Color(second)));
  }

  private static Map<Integer, TokenSemantic> colorsBySemantic() {
    Map<Integer, TokenSemantic> colors = new HashMap<>();
    colors.put(0xFF2E97, TokenSemantic.KEYWORD);
    colors.put(0x39FF88, TokenSemantic.CONSTANT);
    colors.put(0xE4E1F5, TokenSemantic.TEXT);
    colors.put(0xFF9EC7, TokenSemantic.PARAMETER);
    colors.put(0xC77DFF, TokenSemantic.TYPE);
    colors.put(0x00E5FF, TokenSemantic.FUNCTION);
    colors.put(0xFF7B54, TokenSemantic.NUMBER);
    colors.put(0xFCEE0A, TokenSemantic.STRING);
    colors.put(0x8C7BFF, TokenSemantic.ANNOTATION);
    colors.put(0x6C6590, TokenSemantic.COMMENT);
    colors.put(0xFFB000, TokenSemantic.WARNING);
    colors.put(0xFF3B3B, TokenSemantic.ERROR);
    return Map.copyOf(colors);
  }
}
