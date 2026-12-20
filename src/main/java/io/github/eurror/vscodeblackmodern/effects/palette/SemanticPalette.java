package io.github.eurror.vscodeblackmodern.effects.palette;

import static io.github.eurror.vscodeblackmodern.effects.palette.PaletteColors.*;
import static io.github.eurror.vscodeblackmodern.effects.palette.TokenSemantic.*;

import java.awt.Color;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public enum SemanticPalette {
  RAINY_NOIR(
      new Style(KEYWORD, 0xE6E8EA, stops(0xE6E8EA, 0x8E9AA6), rgba(0xE6E8EA, 0x26), 12),
      new Style(FUNCTION, 0xC9A66B, stops(0xE0C08A, 0x9C7E52), rgba(0xC9A66B, 0x4D), 24),
      new Style(TYPE, 0xA9B4BE, stops(0xA9B4BE, 0x7A8794)),
      new Style(NUMBER, 0x8FA6BC, stops(0x8FA6BC, 0x8E9AA6)),
      new Style(STRING, 0x8E9AA6, stops(0x8FA6BC, 0x8E9AA6)),
      new Style(CONSTANT, 0xD8DCE0),
      new Style(TEXT, 0xC9CDD1),
      new Style(PARAMETER, 0xAEB4BA),
      new Style(ANNOTATION, 0x7A838C),
      new Style(COMMENT, 0x5E666E),
      new Style(ERROR, null, stops(0xE0726E, 0xD05C5A), rgba(0xD05C5A, 0x59), 24)),
  NEON_OVERDRIVE(
      new Style(KEYWORD, 0xFF2E97, stops(0xFF2E97, 0xFF8A3D), rgba(0xFF2E97, 0xB3), 12),
      new Style(FUNCTION, 0x00E5FF, stops(0x00E5FF, 0xB48CFF), rgba(0x00E5FF, 0x99), 12),
      new Style(CONSTANT, 0x39FF88, stops(0x39FF88, 0xFCEE0A), rgba(0x39FF88, 0x80), 12),
      new Style(STRING, 0xFCEE0A, stops(0xFCEE0A, 0xFF9E40), rgba(0xFCEE0A, 0x66), 12),
      new Style(TYPE, 0xC77DFF, stops(0xC77DFF, 0xFF5CC8), rgba(0xC77DFF, 0x80), 12),
      new Style(ERROR, 0xFF3B3B, null, rgba(0xFF3B3B, 0xB3), 12),
      new Style(TEXT, 0xE4E1F5),
      new Style(PARAMETER, 0xFF9EC7),
      new Style(NUMBER, 0xFF7B54),
      new Style(ANNOTATION, 0x8C7BFF),
      new Style(COMMENT, 0x6C6590),
      new Style(WARNING, 0xFFB000));

  private final Map<Integer, TokenSemantic> colors;
  private final int maxGlowRadius;
  private final Map<TokenSemantic, Style> styles = new EnumMap<>(TokenSemantic.class);
  private final Map<TokenSemantic, Color> gradientGlows = new EnumMap<>(TokenSemantic.class);

  SemanticPalette(Style... definitions) {
    Map<Integer, TokenSemantic> byColor = new HashMap<>();
    int maxRadius = 0;
    for (Style style : definitions) {
      if (style.rgb != null) byColor.put(style.rgb, style.token);
      maxRadius = Math.max(maxRadius, style.radius);
      styles.put(style.token, style);
      gradientGlows.put(style.token, alignGlow(style.glow, style.gradient));
    }
    colors = Map.copyOf(byColor);
    maxGlowRadius = maxRadius;
  }

  public int maxGlowRadius() {
    return maxGlowRadius;
  }

  public TokenSemantic semanticForColor(Color color) {
    return color == null ? null : colors.get(color.getRGB() & 0xFFFFFF);
  }

  public List<Color> stopsFor(TokenSemantic semantic) {
    Style style = styles.get(semantic);
    return style == null ? null : style.gradient;
  }

  public Color glowColor(TokenSemantic semantic, boolean gradientActive) {
    if (gradientActive) return gradientGlows.get(semantic);
    Style style = styles.get(semantic);
    return style == null ? null : style.glow;
  }

  public int glowRadius(TokenSemantic semantic) {
    Style style = styles.get(semantic);
    return style == null ? 0 : style.radius;
  }

  private record Style(
      TokenSemantic token, Integer rgb, List<Color> gradient, Color glow, int radius) {
    Style(TokenSemantic token, int rgb, List<Color> gradient) {
      this(token, rgb, gradient, null, 0);
    }

    Style(TokenSemantic token, int rgb) {
      this(token, rgb, null);
    }
  }
}
