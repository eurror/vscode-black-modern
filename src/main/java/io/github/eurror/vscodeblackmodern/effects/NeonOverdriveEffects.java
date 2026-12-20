package io.github.eurror.vscodeblackmodern.effects;

import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class NeonOverdriveEffects {
  enum Semantic {
    KEYWORD,
    CONSTANT,
    TEXT,
    PARAMETER,
    TYPE,
    FUNCTION,
    NUMBER,
    STRING,
    ANNOTATION,
    COMMENT,
    WARNING,
    ERROR
  }

  private static final Map<Semantic, List<Color>> GRADIENTS =
      Map.of(
          Semantic.KEYWORD, colors(0xFF2E97, 0xFF8A3D),
          Semantic.FUNCTION, colors(0x00E5FF, 0xB48CFF),
          Semantic.CONSTANT, colors(0x39FF88, 0xFCEE0A),
          Semantic.STRING, colors(0xFCEE0A, 0xFF9E40),
          Semantic.TYPE, colors(0xC77DFF, 0xFF5CC8));

  private static final Map<Semantic, String> GRADIENT_NAMES =
      Map.of(
          Semantic.KEYWORD, "Synthwave",
          Semantic.FUNCTION, "Ice Hack",
          Semantic.CONSTANT, "Toxic",
          Semantic.STRING, "Voltage",
          Semantic.TYPE, "Plasma");

  private static final Map<Integer, Semantic> COLORS = colorsBySemantic();

  private static final Map<Semantic, Color> GLOWS =
      Map.of(
          Semantic.KEYWORD, new Color(0xFF, 0x2E, 0x97, 0xB3),
          Semantic.FUNCTION, new Color(0x00, 0xE5, 0xFF, 0x99),
          Semantic.STRING, new Color(0xFC, 0xEE, 0x0A, 0x66),
          Semantic.CONSTANT, new Color(0x39, 0xFF, 0x88, 0x80),
          Semantic.TYPE, new Color(0xC7, 0x7D, 0xFF, 0x80),
          Semantic.ERROR, new Color(0xFF, 0x3B, 0x3B, 0xB3));

  private NeonOverdriveEffects() {}

  static List<Color> stopsFor(Semantic semantic) {
    return semantic == null ? null : GRADIENTS.get(semantic);
  }

  static String gradientName(Semantic semantic) {
    return semantic == null ? null : GRADIENT_NAMES.get(semantic);
  }

  static Semantic semanticForColor(Color color) {
    return color == null ? null : COLORS.get(color.getRGB() & 0xFFFFFF);
  }

  static Color glowColor(Semantic semantic) {
    return semantic == null ? null : GLOWS.get(semantic);
  }

  static Color glowColor(Semantic semantic, boolean gradientActive) {
    Color color = glowColor(semantic);
    List<Color> stops = gradientActive ? stopsFor(semantic) : null;
    if (color == null || stops == null) return color;
    Color first = stops.getFirst();
    return new Color(first.getRed(), first.getGreen(), first.getBlue(), color.getAlpha());
  }

  static int glowRadius(Semantic semantic) {
    if (semantic == null) return 0;
    return switch (semantic) {
      case KEYWORD, FUNCTION, STRING, CONSTANT, TYPE, ERROR -> 12;
      default -> 0;
    };
  }

  private static List<Color> colors(int first, int second) {
    return List.of(new Color(first), new Color(second));
  }

  private static Map<Integer, Semantic> colorsBySemantic() {
    Map<Integer, Semantic> colors = new HashMap<>();
    colors.put(0xFF2E97, Semantic.KEYWORD);
    colors.put(0x39FF88, Semantic.CONSTANT);
    colors.put(0xE4E1F5, Semantic.TEXT);
    colors.put(0xFF9EC7, Semantic.PARAMETER);
    colors.put(0xC77DFF, Semantic.TYPE);
    colors.put(0x00E5FF, Semantic.FUNCTION);
    colors.put(0xFF7B54, Semantic.NUMBER);
    colors.put(0xFCEE0A, Semantic.STRING);
    colors.put(0x8C7BFF, Semantic.ANNOTATION);
    colors.put(0x6C6590, Semantic.COMMENT);
    colors.put(0xFFB000, Semantic.WARNING);
    colors.put(0xFF3B3B, Semantic.ERROR);
    return Map.copyOf(colors);
  }
}
