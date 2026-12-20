package io.github.eurror.vscodeblackmodern.effects.palette;

import static io.github.eurror.vscodeblackmodern.ColorContrast.contrast;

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
        SemanticPalette.RAINY_NOIR.stopsFor(semantic));
  }

  private static Color color(String value) {
    return new Color(Integer.parseInt(value, 16));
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
      List<Color> stops = SemanticPalette.RAINY_NOIR.stopsFor(semantic);
      assertNotNull(semantic.name(), stops);
      assertEquals(2, stops.size());
      for (Color stop : stops) {
        assertTrue(
            semantic + " stop " + stop, contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
    assertEquals(
        SemanticPalette.RAINY_NOIR.stopsFor(TokenSemantic.NUMBER),
        SemanticPalette.RAINY_NOIR.stopsFor(TokenSemantic.STRING));
  }

  public void testGlowRgbaRadiusAndExcludedSemanticKindsAreExact() {
    assertEquals(
        new Color(0xC9, 0xA6, 0x6B, 0x4D),
        SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.FUNCTION, false));
    assertEquals(
        new Color(0xD0, 0x5C, 0x5A, 0x59),
        SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.ERROR, false));
    assertEquals(
        new Color(0xE6, 0xE8, 0xEA, 0x26),
        SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.KEYWORD, false));
    for (TokenSemantic semantic : TokenSemantic.values()) {
      Color glow = SemanticPalette.RAINY_NOIR.glowColor(semantic, false);
      if (glow != null) assertTrue(semantic + " opacity exceeds 35%", glow.getAlpha() <= 89);
    }
    assertEquals(
        EffectsSettings.MAX_RADIUS, SemanticPalette.RAINY_NOIR.glowRadius(TokenSemantic.FUNCTION));
    assertEquals(
        EffectsSettings.MAX_RADIUS, SemanticPalette.RAINY_NOIR.glowRadius(TokenSemantic.ERROR));
    assertEquals(12, SemanticPalette.RAINY_NOIR.glowRadius(TokenSemantic.KEYWORD));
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
      assertNull(semantic.toString(), SemanticPalette.RAINY_NOIR.glowColor(semantic, false));
      assertEquals(0, SemanticPalette.RAINY_NOIR.glowRadius(semantic));
    }
  }

  public void testGlowUsesGradientFirstStopRgbButPreservesSpecifiedAlpha() {
    Color keyword = SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.KEYWORD, true);
    assertEquals(new Color(0xE6, 0xE8, 0xEA, 0x26), keyword);
    Color function = SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.FUNCTION, true);
    assertTrue(function instanceof JBColor);
    assertEquals(new Color(0xE0, 0xC0, 0x8A, 0x4D), function);
    Color error = SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.ERROR, true);
    assertEquals(new Color(0xE0, 0x72, 0x6E, 0x59), error);
    Color plain = SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.FUNCTION, false);
    assertEquals(new Color(0xC9, 0xA6, 0x6B, 0x4D), plain);
    assertNull(SemanticPalette.RAINY_NOIR.glowColor(TokenSemantic.STRING, true));
  }

  public void testUnknownAndNullSemanticInputsHaveNoEffects() {
    assertNull(SemanticPalette.RAINY_NOIR.stopsFor(null));
    assertNull(SemanticPalette.RAINY_NOIR.glowColor(null, false));
    assertNull(SemanticPalette.RAINY_NOIR.glowColor(null, true));
    assertNull(SemanticPalette.RAINY_NOIR.semanticForColor(null));
    assertEquals(0, SemanticPalette.RAINY_NOIR.glowRadius(null));
  }

  public void testRainyNoirOverridesDoNotChangeLegacyEffectDefaults() {
    EffectsSettings.Values defaults = new EffectsSettings.Values();
    assertEquals(6, defaults.glowRadius);
    assertEquals(60, defaults.glowOpacity);
    assertEquals(45, defaults.gradientHueShift);
    assertEquals(ChristmasGradientPresets.DEFAULT, defaults.gradientPreset);
  }
}
