package io.github.eurror.vscodeblackmodern.settings;

import static io.github.eurror.vscodeblackmodern.effects.palette.PaletteColors.*;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class ChristmasGradientPresets {
  public static final String DEFAULT = "Christmas";
  private static final List<Preset> PRESETS =
      List.of(
          preset("Candy Cane", Token.KEYWORD, 0xF25563, 0xFFE5E9),
          preset("Golden Star", Token.FUNCTION, 0xFFE38A, 0xFF9F1C),
          preset("Pine", Token.STRING, 0x52B788, 0xB7E4C7),
          preset("Frost", Token.TYPE, 0x8ECAE6, 0xE0F4FF),
          preset("Aurora", Token.CONSTANT, 0x8ECAE6, 0xCDB4DB),
          preset("Garland", Token.UI_ACCENT, 0xF25563, 0xF4D35E, 0x52B788));
  private static final Map<Token, Preset> BY_TOKEN =
      PRESETS.stream().collect(Collectors.toUnmodifiableMap(Preset::token, preset -> preset));
  private static final Map<Integer, Token> COLOR_TOKENS =
      Map.of(
          0xF25563, Token.KEYWORD,
          0xF4D35E, Token.FUNCTION,
          0x7BC67E, Token.STRING,
          0x8ECAE6, Token.TYPE,
          0xFF8FA3, Token.CONSTANT);
  private static final Map<Integer, Color> GLOW_COLORS =
      Map.of(
          0xF25563, rgba(0xF25563, 0x66),
          0xF4D35E, rgba(0xF4D35E, 0x80),
          0x8ECAE6, rgba(0x8ECAE6, 0x59),
          0xFFB347, rgba(0xFFB347, 0x4D),
          0xFF8FA3, rgba(0xFF8FA3, 0x4D));

  private ChristmasGradientPresets() {}

  static List<String> names() {
    List<String> names = new ArrayList<>();
    names.add(DEFAULT);
    PRESETS.forEach(preset -> names.add(preset.name()));
    return List.copyOf(names);
  }

  static boolean contains(String name) {
    return DEFAULT.equals(name) || PRESETS.stream().anyMatch(preset -> preset.name().equals(name));
  }

  static Preset get(String name) {
    return PRESETS.stream()
        .filter(preset -> preset.name().equals(name))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown Christmas gradient: " + name));
  }

  public static List<Color> stopsFor(String name, Color syntaxColor) {
    Token token = COLOR_TOKENS.get(syntaxColor.getRGB() & 0xFFFFFF);
    if (token == null) return null;
    Preset preset = BY_TOKEN.get(token);
    return DEFAULT.equals(name) || preset.name().equals(name) ? preset.stops() : null;
  }

  static Color glowColor(Color syntaxColor) {
    return GLOW_COLORS.get(syntaxColor.getRGB() & 0xFFFFFF);
  }

  public static Color glowColor(Color syntaxColor, String preset, boolean gradientActive) {
    Color glow = glowColor(syntaxColor);
    return gradientActive ? alignGlow(glow, stopsFor(preset, syntaxColor)) : glow;
  }

  static List<Color> previewStops(String name) {
    return (DEFAULT.equals(name) ? BY_TOKEN.get(Token.UI_ACCENT) : get(name)).stops();
  }

  private static Preset preset(String name, Token token, int... colors) {
    return new Preset(name, token, stops(colors));
  }

  enum Token {
    KEYWORD,
    FUNCTION,
    STRING,
    TYPE,
    CONSTANT,
    UI_ACCENT
  }

  record Preset(String name, Token token, List<Color> stops) {
    Preset {
      stops = List.copyOf(stops);
    }
  }
}
