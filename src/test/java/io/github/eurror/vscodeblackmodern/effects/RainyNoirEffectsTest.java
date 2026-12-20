package io.github.eurror.vscodeblackmodern.effects;

import java.awt.Color;
import java.util.List;
import junit.framework.TestCase;

public class RainyNoirEffectsTest extends TestCase {
  public void testNamedGradientsHaveExactSemanticStops() {
    assertStops(RainyNoirEffects.Semantic.KEYWORD, "E6E8EA", "8E9AA6");
    assertStops(RainyNoirEffects.Semantic.FUNCTION, "E0C08A", "9C7E52");
    assertStops(RainyNoirEffects.Semantic.TYPE, "A9B4BE", "7A8794");
    assertStops(RainyNoirEffects.Semantic.NUMBER, "8FA6BC", "8E9AA6");
    assertStops(RainyNoirEffects.Semantic.STRING, "8FA6BC", "8E9AA6");
    assertStops(RainyNoirEffects.Semantic.ERROR, "E0726E", "D05C5A");
  }

  public void testRainyNoirGradientNamesMapToTheirSpecifiedSemanticKinds() {
    assertEquals("Headlights", RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.KEYWORD));
    assertEquals("Streetlamp", RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.FUNCTION));
    assertEquals("Fog", RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.TYPE));
    assertEquals("Drizzle", RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.NUMBER));
    assertEquals("Drizzle", RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.STRING));
    assertEquals("Neon Sign", RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.ERROR));
    assertNull(RainyNoirEffects.gradientName(RainyNoirEffects.Semantic.COMMENT));
  }

  public void testEveryGradientStopMeetsContrastAndRetainsItsSpecifiedHueFamily() {
    int background = 0x0F1113;
    for (RainyNoirEffects.Semantic semantic :
        List.of(
            RainyNoirEffects.Semantic.KEYWORD,
            RainyNoirEffects.Semantic.FUNCTION,
            RainyNoirEffects.Semantic.TYPE,
            RainyNoirEffects.Semantic.NUMBER,
            RainyNoirEffects.Semantic.STRING,
            RainyNoirEffects.Semantic.ERROR)) {
      List<Color> stops = RainyNoirEffects.stopsFor(semantic);
      assertEquals(2, stops.size());
      for (Color stop : stops) {
        assertTrue(
            semantic + " stop " + stop, contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
    assertEquals(
        RainyNoirEffects.stopsFor(RainyNoirEffects.Semantic.NUMBER),
        RainyNoirEffects.stopsFor(RainyNoirEffects.Semantic.STRING));
  }

  public void testGlowRgbaRadiusAndExcludedSemanticKindsAreExact() {
    assertEquals(
        new Color(0xC9, 0xA6, 0x6B, 0x4D),
        RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.FUNCTION));
    assertEquals(
        new Color(0xD0, 0x5C, 0x5A, 0x59),
        RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.ERROR));
    assertEquals(
        new Color(0xE6, 0xE8, 0xEA, 0x26),
        RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.KEYWORD));
    for (RainyNoirEffects.Semantic semantic : RainyNoirEffects.Semantic.values()) {
      Color glow = RainyNoirEffects.glowColor(semantic);
      if (glow != null) assertTrue(semantic + " opacity exceeds 35%", glow.getAlpha() <= 89);
    }
    assertEquals(
        EffectsSettings.MAX_RADIUS,
        RainyNoirEffects.glowRadius(RainyNoirEffects.Semantic.FUNCTION));
    assertEquals(
        EffectsSettings.MAX_RADIUS, RainyNoirEffects.glowRadius(RainyNoirEffects.Semantic.ERROR));
    assertEquals(12, RainyNoirEffects.glowRadius(RainyNoirEffects.Semantic.KEYWORD));
    for (RainyNoirEffects.Semantic semantic :
        List.of(
            RainyNoirEffects.Semantic.CONSTANT,
            RainyNoirEffects.Semantic.TEXT,
            RainyNoirEffects.Semantic.PARAMETER,
            RainyNoirEffects.Semantic.TYPE,
            RainyNoirEffects.Semantic.NUMBER,
            RainyNoirEffects.Semantic.STRING,
            RainyNoirEffects.Semantic.ANNOTATION,
            RainyNoirEffects.Semantic.COMMENT)) {
      assertNull(semantic.toString(), RainyNoirEffects.glowColor(semantic));
      assertEquals(0, RainyNoirEffects.glowRadius(semantic));
    }
  }

  public void testGlowUsesGradientFirstStopRgbButPreservesSpecifiedAlpha() {
    Color keyword = RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.KEYWORD, true);
    assertEquals(new Color(0xE6, 0xE8, 0xEA, 0x26), keyword);
    Color function = RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.FUNCTION, true);
    assertEquals(new Color(0xE0, 0xC0, 0x8A, 0x4D), function);
    Color error = RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.ERROR, true);
    assertEquals(new Color(0xE0, 0x72, 0x6E, 0x59), error);
    Color plain = RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.FUNCTION, false);
    assertEquals(new Color(0xC9, 0xA6, 0x6B, 0x4D), plain);
    assertNull(RainyNoirEffects.glowColor(RainyNoirEffects.Semantic.STRING, true));
  }

  public void testUnknownAndNullSemanticInputsHaveNoEffects() {
    assertNull(RainyNoirEffects.stopsFor(null));
    assertNull(RainyNoirEffects.gradientName(null));
    assertNull(RainyNoirEffects.glowColor(null));
    assertNull(RainyNoirEffects.glowColor(null, true));
    assertNull(RainyNoirEffects.semanticForColor(null));
    assertEquals(0, RainyNoirEffects.glowRadius(null));
  }

  public void testRainyNoirOverridesDoNotChangeLegacyEffectDefaults() {
    EffectsSettings.Values defaults = new EffectsSettings.Values();
    assertEquals(6, defaults.glowRadius);
    assertEquals(60, defaults.glowOpacity);
    assertEquals(45, defaults.gradientHueShift);
    assertEquals(ChristmasGradientPresets.DEFAULT, defaults.gradientPreset);
  }

  private static void assertStops(RainyNoirEffects.Semantic semantic, String first, String second) {
    assertEquals(
        semantic.toString(),
        List.of(color(first), color(second)),
        RainyNoirEffects.stopsFor(semantic));
  }

  private static Color color(String value) {
    return new Color(Integer.parseInt(value, 16));
  }

  private static double contrast(int foreground, int background) {
    double foregroundLuminance = luminance(foreground);
    double backgroundLuminance = luminance(background);
    return (Math.max(foregroundLuminance, backgroundLuminance) + 0.05)
        / (Math.min(foregroundLuminance, backgroundLuminance) + 0.05);
  }

  private static double luminance(int rgb) {
    return 0.2126 * linear((rgb >> 16) & 255)
        + 0.7152 * linear((rgb >> 8) & 255)
        + 0.0722 * linear(rgb & 255);
  }

  private static double linear(int channel) {
    double value = channel / 255.0;
    return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
  }
}
