package io.github.eurror.vscodeblackmodern.effects.palette;

import com.intellij.ui.JBColor;
import io.github.eurror.vscodeblackmodern.settings.ChristmasGradientPresets;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.util.List;
import junit.framework.TestCase;

public class RainyNoirEffectsTest extends TestCase {
  private static void assertStops(TokenSemantic semantic, String first, String second) {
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

  public void testNamedGradientsHaveExactSemanticStops() {
    assertStops(TokenSemantic.KEYWORD, "E6E8EA", "8E9AA6");
    assertStops(TokenSemantic.FUNCTION, "E0C08A", "9C7E52");
    assertStops(TokenSemantic.TYPE, "A9B4BE", "7A8794");
    assertStops(TokenSemantic.NUMBER, "8FA6BC", "8E9AA6");
    assertStops(TokenSemantic.STRING, "8FA6BC", "8E9AA6");
    assertStops(TokenSemantic.ERROR, "E0726E", "D05C5A");
  }

  public void testEveryGradientStopMeetsContrastAndRetainsItsSpecifiedHueFamily() {
    int background = 0x0F1113;
    for (TokenSemantic semantic :
        List.of(
            TokenSemantic.KEYWORD,
            TokenSemantic.FUNCTION,
            TokenSemantic.TYPE,
            TokenSemantic.NUMBER,
            TokenSemantic.STRING,
            TokenSemantic.ERROR)) {
      List<Color> stops = RainyNoirEffects.stopsFor(semantic);
      assertEquals(2, stops.size());
      for (Color stop : stops) {
        assertTrue(
            semantic + " stop " + stop, contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
    assertEquals(
        RainyNoirEffects.stopsFor(TokenSemantic.NUMBER),
        RainyNoirEffects.stopsFor(TokenSemantic.STRING));
  }

  public void testGlowRgbaRadiusAndExcludedSemanticKindsAreExact() {
    assertEquals(
        new Color(0xC9, 0xA6, 0x6B, 0x4D), RainyNoirEffects.glowColor(TokenSemantic.FUNCTION));
    assertEquals(
        new Color(0xD0, 0x5C, 0x5A, 0x59), RainyNoirEffects.glowColor(TokenSemantic.ERROR));
    assertEquals(
        new Color(0xE6, 0xE8, 0xEA, 0x26), RainyNoirEffects.glowColor(TokenSemantic.KEYWORD));
    for (TokenSemantic semantic : TokenSemantic.values()) {
      Color glow = RainyNoirEffects.glowColor(semantic);
      if (glow != null) assertTrue(semantic + " opacity exceeds 35%", glow.getAlpha() <= 89);
    }
    assertEquals(EffectsSettings.MAX_RADIUS, RainyNoirEffects.glowRadius(TokenSemantic.FUNCTION));
    assertEquals(EffectsSettings.MAX_RADIUS, RainyNoirEffects.glowRadius(TokenSemantic.ERROR));
    assertEquals(12, RainyNoirEffects.glowRadius(TokenSemantic.KEYWORD));
    for (TokenSemantic semantic :
        List.of(
            TokenSemantic.CONSTANT,
            TokenSemantic.TEXT,
            TokenSemantic.PARAMETER,
            TokenSemantic.TYPE,
            TokenSemantic.NUMBER,
            TokenSemantic.STRING,
            TokenSemantic.ANNOTATION,
            TokenSemantic.COMMENT)) {
      assertNull(semantic.toString(), RainyNoirEffects.glowColor(semantic));
      assertEquals(0, RainyNoirEffects.glowRadius(semantic));
    }
  }

  public void testGlowUsesGradientFirstStopRgbButPreservesSpecifiedAlpha() {
    Color keyword = RainyNoirEffects.glowColor(TokenSemantic.KEYWORD, true);
    assertEquals(new Color(0xE6, 0xE8, 0xEA, 0x26), keyword);
    Color function = RainyNoirEffects.glowColor(TokenSemantic.FUNCTION, true);
    assertTrue(function instanceof JBColor);
    assertEquals(new Color(0xE0, 0xC0, 0x8A, 0x4D), function);
    Color error = RainyNoirEffects.glowColor(TokenSemantic.ERROR, true);
    assertEquals(new Color(0xE0, 0x72, 0x6E, 0x59), error);
    Color plain = RainyNoirEffects.glowColor(TokenSemantic.FUNCTION, false);
    assertEquals(new Color(0xC9, 0xA6, 0x6B, 0x4D), plain);
    assertNull(RainyNoirEffects.glowColor(TokenSemantic.STRING, true));
  }

  public void testUnknownAndNullSemanticInputsHaveNoEffects() {
    assertNull(RainyNoirEffects.stopsFor(null));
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
}
