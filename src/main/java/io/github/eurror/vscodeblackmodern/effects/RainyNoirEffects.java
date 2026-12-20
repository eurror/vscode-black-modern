package io.github.eurror.vscodeblackmodern.effects;

import java.awt.Color;
import java.util.List;
import java.util.Map;

final class RainyNoirEffects {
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
    ERROR
  }

  private static final Map<Semantic, List<Color>> GRADIENTS =
      Map.of(
          Semantic.KEYWORD, colors(0xE6E8EA, 0x8E9AA6),
          Semantic.FUNCTION, colors(0xE0C08A, 0x9C7E52),
          Semantic.TYPE, colors(0xA9B4BE, 0x7A8794),
          Semantic.NUMBER, colors(0x8FA6BC, 0x8E9AA6),
          Semantic.STRING, colors(0x8FA6BC, 0x8E9AA6),
          Semantic.ERROR, colors(0xE0726E, 0xD05C5A));

  private static final Map<Semantic, String> GRADIENT_NAMES =
      Map.of(
          Semantic.KEYWORD, "Headlights",
          Semantic.FUNCTION, "Streetlamp",
          Semantic.TYPE, "Fog",
          Semantic.NUMBER, "Drizzle",
          Semantic.STRING, "Drizzle",
          Semantic.ERROR, "Neon Sign");

  private static final Map<Integer, Semantic> COLORS =
      Map.of(
          0xE6E8EA, Semantic.KEYWORD,
          0xD8DCE0, Semantic.CONSTANT,
          0xC9CDD1, Semantic.TEXT,
          0xAEB4BA, Semantic.PARAMETER,
          0xA9B4BE, Semantic.TYPE,
          0xC9A66B, Semantic.FUNCTION,
          0x8FA6BC, Semantic.NUMBER,
          0x8E9AA6, Semantic.STRING,
          0x7A838C, Semantic.ANNOTATION,
          0x5E666E, Semantic.COMMENT);

  private static final Map<Semantic, Color> GLOWS =
      Map.of(
          Semantic.KEYWORD, new Color(0xE6, 0xE8, 0xEA, 0x26),
          Semantic.FUNCTION, new Color(0xC9, 0xA6, 0x6B, 0x4D),
          Semantic.ERROR, new Color(0xD0, 0x5C, 0x5A, 0x59));

  private RainyNoirEffects() {}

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
      case FUNCTION, ERROR -> EffectsSettings.MAX_RADIUS;
      case KEYWORD -> 12;
      default -> 0;
    };
  }

  private static List<Color> colors(int first, int second) {
    return List.of(new Color(first), new Color(second));
  }
}
