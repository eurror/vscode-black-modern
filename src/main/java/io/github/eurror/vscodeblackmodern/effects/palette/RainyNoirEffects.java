package io.github.eurror.vscodeblackmodern.effects.palette;

import com.intellij.ui.JBColor;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.util.List;
import java.util.Map;

public final class RainyNoirEffects {
  private static final Map<TokenSemantic, List<Color>> GRADIENTS =
      Map.of(
          TokenSemantic.KEYWORD, colors(0xE6E8EA, 0x8E9AA6),
          TokenSemantic.FUNCTION, colors(0xE0C08A, 0x9C7E52),
          TokenSemantic.TYPE, colors(0xA9B4BE, 0x7A8794),
          TokenSemantic.NUMBER, colors(0x8FA6BC, 0x8E9AA6),
          TokenSemantic.STRING, colors(0x8FA6BC, 0x8E9AA6),
          TokenSemantic.ERROR, colors(0xE0726E, 0xD05C5A));

  private static final Map<Integer, TokenSemantic> COLORS =
      Map.of(
          0xE6E8EA, TokenSemantic.KEYWORD,
          0xD8DCE0, TokenSemantic.CONSTANT,
          0xC9CDD1, TokenSemantic.TEXT,
          0xAEB4BA, TokenSemantic.PARAMETER,
          0xA9B4BE, TokenSemantic.TYPE,
          0xC9A66B, TokenSemantic.FUNCTION,
          0x8FA6BC, TokenSemantic.NUMBER,
          0x8E9AA6, TokenSemantic.STRING,
          0x7A838C, TokenSemantic.ANNOTATION,
          0x5E666E, TokenSemantic.COMMENT);

  private static final Map<TokenSemantic, Color> GLOWS =
      Map.of(
          TokenSemantic.KEYWORD,
              new JBColor(new Color(0xE6, 0xE8, 0xEA, 0x26), new Color(0xE6, 0xE8, 0xEA, 0x26)),
          TokenSemantic.FUNCTION,
              new JBColor(new Color(0xC9, 0xA6, 0x6B, 0x4D), new Color(0xC9, 0xA6, 0x6B, 0x4D)),
          TokenSemantic.ERROR,
              new JBColor(new Color(0xD0, 0x5C, 0x5A, 0x59), new Color(0xD0, 0x5C, 0x5A, 0x59)));

  private RainyNoirEffects() {}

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
      case FUNCTION, ERROR -> EffectsSettings.MAX_RADIUS;
      case KEYWORD -> 12;
      default -> 0;
    };
  }

  private static List<Color> colors(int first, int second) {
    return List.of(
        new JBColor(new Color(first), new Color(first)),
        new JBColor(new Color(second), new Color(second)));
  }
}
