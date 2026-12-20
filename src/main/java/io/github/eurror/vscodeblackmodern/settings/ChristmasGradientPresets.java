package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.ui.JBColor;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.geom.Point2D;
import java.io.Serial;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JPanel;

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
  private static final Map<Integer, Token> COLOR_TOKENS =
      Map.of(
          0xF25563, Token.KEYWORD,
          0xF4D35E, Token.FUNCTION,
          0x7BC67E, Token.STRING,
          0x8ECAE6, Token.TYPE,
          0xFF8FA3, Token.CONSTANT);
  private static final Map<Integer, Color> GLOW_COLORS =
      Map.of(
          0xF25563,
              new JBColor(new Color(0xF2, 0x55, 0x63, 0x66), new Color(0xF2, 0x55, 0x63, 0x66)),
          0xF4D35E,
              new JBColor(new Color(0xF4, 0xD3, 0x5E, 0x80), new Color(0xF4, 0xD3, 0x5E, 0x80)),
          0x8ECAE6,
              new JBColor(new Color(0x8E, 0xCA, 0xE6, 0x59), new Color(0x8E, 0xCA, 0xE6, 0x59)),
          0xFFB347,
              new JBColor(new Color(0xFF, 0xB3, 0x47, 0x4D), new Color(0xFF, 0xB3, 0x47, 0x4D)),
          0xFF8FA3,
              new JBColor(new Color(0xFF, 0x8F, 0xA3, 0x4D), new Color(0xFF, 0x8F, 0xA3, 0x4D)));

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
    if (DEFAULT.equals(name)) {
      String presetName =
          switch (token) {
            case KEYWORD -> "Candy Cane";
            case FUNCTION -> "Golden Star";
            case STRING -> "Pine";
            case TYPE -> "Frost";
            case CONSTANT -> "Aurora";
            case UI_ACCENT -> throw new IllegalStateException("UI accent is not syntax");
          };
      return get(presetName).stops();
    }
    Preset preset = get(name);
    return preset.token() == token ? preset.stops() : null;
  }

  public static Color glowColor(Color syntaxColor) {
    return GLOW_COLORS.get(syntaxColor.getRGB() & 0xFFFFFF);
  }

  static List<Color> previewStops(String name) {
    return get(DEFAULT.equals(name) ? "Garland" : name).stops();
  }

  private static Preset preset(String name, Token token, int... stops) {
    List<Color> colors = new ArrayList<>(stops.length);
    for (int stop : stops) colors.add(new JBColor(new Color(stop), new Color(stop)));
    return new Preset(name, token, colors);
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

  static final class Preview extends JPanel {
    @Serial private static final long serialVersionUID = 1L;
    private transient List<Color> stops = previewStops(DEFAULT);

    Preview() {
      setPreferredSize(new java.awt.Dimension(160, 18));
      setOpaque(false);
    }

    void setPreset(String name) {
      stops = previewStops(name);
      repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      super.paintComponent(graphics);
      if (getWidth() <= 0 || getHeight() <= 0) return;
      float[] fractions = new float[stops.size()];
      for (int i = 0; i < fractions.length; i++) fractions[i] = i / (float) (fractions.length - 1);
      Graphics2D g2 = (Graphics2D) graphics.create();
      try {
        g2.setPaint(
            new LinearGradientPaint(
                new Point2D.Float(0, 0),
                new Point2D.Float(getWidth(), 0),
                fractions,
                stops.toArray(Color[]::new)));
        g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 8, 8);
      } finally {
        g2.dispose();
      }
    }
  }
}
