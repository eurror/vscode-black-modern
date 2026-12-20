package io.github.eurror.vscodeblackmodern.settings;

import java.awt.Color;
import java.util.List;
import junit.framework.TestCase;

public class ChristmasGradientPresetsTest extends TestCase {
  private static void assertPreset(
      String name, ChristmasGradientPresets.Token token, String... stops) {
    ChristmasGradientPresets.Preset preset = ChristmasGradientPresets.get(name);
    assertEquals(name, token, preset.token());
    assertEquals(name, colors(stops), preset.stops());
  }

  private static List<Color> colors(String... values) {
    return java.util.Arrays.stream(values)
        .map(value -> new Color(Integer.parseInt(value, 16)))
        .toList();
  }

  private static double contrast(int foreground, int background) {
    double foregroundLuminance = luminance(foreground);
    double backgroundLuminance = luminance(background);
    return (Math.max(foregroundLuminance, backgroundLuminance) + 0.05)
        / (Math.min(foregroundLuminance, backgroundLuminance) + 0.05);
  }

  private static double luminance(int rgb) {
    double red = linear((rgb >> 16) & 255);
    double green = linear((rgb >> 8) & 255);
    double blue = linear(rgb & 255);
    return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
  }

  private static double linear(int channel) {
    double value = channel / 255.0;
    return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
  }

  public void testNamedPresetsExposeExactColorStopsAndSemanticKinds() {
    assertPreset("Candy Cane", ChristmasGradientPresets.Token.KEYWORD, "F25563", "FFE5E9");
    assertPreset("Golden Star", ChristmasGradientPresets.Token.FUNCTION, "FFE38A", "FF9F1C");
    assertPreset("Pine", ChristmasGradientPresets.Token.STRING, "52B788", "B7E4C7");
    assertPreset("Frost", ChristmasGradientPresets.Token.TYPE, "8ECAE6", "E0F4FF");
    assertPreset("Aurora", ChristmasGradientPresets.Token.CONSTANT, "8ECAE6", "CDB4DB");
    assertPreset("Garland", ChristmasGradientPresets.Token.UI_ACCENT, "F25563", "F4D35E", "52B788");
  }

  public void testStopsHaveRequiredContrastAndNoPureWhite() {
    int background = 0x0E1A15;
    for (String name : ChristmasGradientPresets.names()) {
      if (ChristmasGradientPresets.DEFAULT.equals(name)) continue;
      ChristmasGradientPresets.Preset preset = ChristmasGradientPresets.get(name);
      for (Color stop : preset.stops()) {
        assertFalse(preset.name() + " uses pure white", Color.WHITE.equals(stop));
        assertTrue(
            preset.name() + " stop " + stop, contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
  }

  public void testChristmasDefaultMapsEachSemanticTokenToItsNamedGradient() {
    assertEquals(
        List.of(new Color(0xF25563), new Color(0xFFE5E9)),
        ChristmasGradientPresets.stopsFor("Christmas", new Color(0xF25563)));
    assertEquals(
        List.of(new Color(0x52B788), new Color(0xB7E4C7)),
        ChristmasGradientPresets.stopsFor("Christmas", new Color(0x7BC67E)));
    assertNull(ChristmasGradientPresets.stopsFor("Garland", new Color(0xF4D35E)));
  }

  public void testGarlandPreviewUsesThreeStopsAndDefaultShowsThemeAccentPreview() {
    List<Color> garland = colors("F25563", "F4D35E", "52B788");
    assertEquals(garland, ChristmasGradientPresets.previewStops("Garland"));
    assertEquals(garland, ChristmasGradientPresets.previewStops("Christmas"));
  }

  public void testGlowColorsUseRequiredRgbaAndExcludePlainTextTokens() {
    assertEquals(
        new Color(0xF2, 0x55, 0x63, 0x66), ChristmasGradientPresets.glowColor(new Color(0xF25563)));
    assertEquals(
        new Color(0xF4, 0xD3, 0x5E, 0x80), ChristmasGradientPresets.glowColor(new Color(0xF4D35E)));
    assertEquals(
        new Color(0x8E, 0xCA, 0xE6, 0x59), ChristmasGradientPresets.glowColor(new Color(0x8ECAE6)));
    assertEquals(
        new Color(0xFF, 0xB3, 0x47, 0x4D), ChristmasGradientPresets.glowColor(new Color(0xFFB347)));
    assertEquals(
        new Color(0xFF, 0x8F, 0xA3, 0x4D), ChristmasGradientPresets.glowColor(new Color(0xFF8FA3)));
    assertNull(ChristmasGradientPresets.glowColor(new Color(0xE8E4D9)));
    assertNull(ChristmasGradientPresets.glowColor(new Color(0x6B8A7A)));
    assertNull(ChristmasGradientPresets.glowColor(new Color(0xE0C9A6)));
    assertNull(ChristmasGradientPresets.glowColor(new Color(0x4A5E53)));
  }
}
