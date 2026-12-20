package io.github.eurror.vscodeblackmodern.effects.palette;

import static io.github.eurror.vscodeblackmodern.ColorContrast.contrast;

import com.intellij.ui.JBColor;
import java.awt.Color;
import java.util.List;
import junit.framework.TestCase;

public class NeonOverdriveEffectsTest extends TestCase {
  private static void assertStops(TokenSemantic semantic, String first, String second) {
    assertEquals(
        List.of(color(first), color(second)), SemanticPalette.NEON_OVERDRIVE.stopsFor(semantic));
  }

  private static Color color(String value) {
    return new Color(Integer.parseInt(value, 16));
  }

  public void testNamedGradientsHaveExactStops() {
    assertStops(TokenSemantic.KEYWORD, "FF2E97", "FF8A3D");
    assertStops(TokenSemantic.FUNCTION, "00E5FF", "B48CFF");
    assertStops(TokenSemantic.CONSTANT, "39FF88", "FCEE0A");
    assertStops(TokenSemantic.STRING, "FCEE0A", "FF9E40");
    assertStops(TokenSemantic.TYPE, "C77DFF", "FF5CC8");
  }

  public void testEverySyntaxAndGradientStopMeetsContrast() {
    int background = 0x0D0B1A;
    for (TokenSemantic semantic : TokenSemantic.values()) {
      int rgb =
          switch (semantic) {
            case KEYWORD -> 0xFF2E97;
            case FUNCTION -> 0x00E5FF;
            case CONSTANT -> 0x39FF88;
            case STRING -> 0xFCEE0A;
            case TYPE -> 0xC77DFF;
            case TEXT -> 0xE4E1F5;
            case PARAMETER -> 0xFF9EC7;
            case NUMBER -> 0xFF7B54;
            case ANNOTATION -> 0x8C7BFF;
            case ERROR -> 0xFF3B3B;
            case WARNING -> 0xFFB000;
            case COMMENT -> 0x6C6590;
          };
      assertEquals(semantic, SemanticPalette.NEON_OVERDRIVE.semanticForColor(new Color(rgb)));
      double minimum = semantic == TokenSemantic.COMMENT ? 3.0 : 4.5;
      assertTrue(semantic + " contrast", contrast(rgb, background) >= minimum);
    }
    for (TokenSemantic token :
        List.of(
            TokenSemantic.KEYWORD,
            TokenSemantic.FUNCTION,
            TokenSemantic.CONSTANT,
            TokenSemantic.STRING,
            TokenSemantic.TYPE)) {
      List<Color> stops = SemanticPalette.NEON_OVERDRIVE.stopsFor(token);
      assertNotNull(token.name(), stops);
      for (Color stop : stops) {
        assertTrue("gradient stop " + stop, contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
  }

  public void testGlowRgbaAndExcludedSemanticKindsAreExact() {
    assertEquals(
        new Color(0xFF, 0x2E, 0x97, 0xB3),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.KEYWORD, false));
    assertEquals(
        new Color(0x00, 0xE5, 0xFF, 0x99),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.FUNCTION, false));
    assertEquals(
        new Color(0xFC, 0xEE, 0x0A, 0x66),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.STRING, false));
    assertEquals(
        new Color(0x39, 0xFF, 0x88, 0x80),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.CONSTANT, false));
    assertEquals(
        new Color(0xC7, 0x7D, 0xFF, 0x80),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.TYPE, false));
    assertEquals(
        new Color(0xFF, 0x3B, 0x3B, 0xB3),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.ERROR, false));
    for (TokenSemantic semantic :
        List.of(
            TokenSemantic.TEXT,
            TokenSemantic.COMMENT,
            TokenSemantic.NUMBER,
            TokenSemantic.PARAMETER,
            TokenSemantic.ANNOTATION,
            TokenSemantic.WARNING)) {
      assertNull(semantic.toString(), SemanticPalette.NEON_OVERDRIVE.glowColor(semantic, false));
      assertEquals(0, SemanticPalette.NEON_OVERDRIVE.glowRadius(semantic));
    }
  }

  public void testGlowUsesGradientFirstStopRgbAndPreservesAlpha() {
    assertTrue(
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.KEYWORD, true) instanceof JBColor);
    assertEquals(
        new Color(0xFF, 0x2E, 0x97, 0xB3),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.KEYWORD, true));
    assertEquals(
        new Color(0x00, 0xE5, 0xFF, 0x99),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.FUNCTION, true));
    assertEquals(
        new Color(0x39, 0xFF, 0x88, 0x80),
        SemanticPalette.NEON_OVERDRIVE.glowColor(TokenSemantic.CONSTANT, true));
  }
}
