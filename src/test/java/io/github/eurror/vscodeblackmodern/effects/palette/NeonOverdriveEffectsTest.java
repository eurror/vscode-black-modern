package io.github.eurror.vscodeblackmodern.effects.palette;

import com.intellij.ui.JBColor;
import java.awt.Color;
import java.util.List;
import junit.framework.TestCase;

public class NeonOverdriveEffectsTest extends TestCase {
  private static void assertStops(TokenSemantic semantic, String first, String second) {
    assertEquals(List.of(color(first), color(second)), NeonOverdriveEffects.stopsFor(semantic));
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

  public void testNamedGradientsHaveExactStops() {
    assertStops(TokenSemantic.KEYWORD, "FF2E97", "FF8A3D");
    assertStops(TokenSemantic.FUNCTION, "00E5FF", "B48CFF");
    assertStops(TokenSemantic.CONSTANT, "39FF88", "FCEE0A");
    assertStops(TokenSemantic.STRING, "FCEE0A", "FF9E40");
    assertStops(TokenSemantic.TYPE, "C77DFF", "FF5CC8");
  }

  public void testEverySyntaxAndGradientStopMeetsContrast() {
    int background = 0x0D0B1A;
    for (TokenSemantic semantic :
        List.of(
            TokenSemantic.KEYWORD,
            TokenSemantic.FUNCTION,
            TokenSemantic.CONSTANT,
            TokenSemantic.STRING,
            TokenSemantic.TYPE,
            TokenSemantic.TEXT,
            TokenSemantic.PARAMETER,
            TokenSemantic.NUMBER,
            TokenSemantic.ANNOTATION,
            TokenSemantic.ERROR,
            TokenSemantic.WARNING)) {
      Color single =
          semantic == TokenSemantic.KEYWORD
              ? new Color(0xFF2E97)
              : semantic == TokenSemantic.FUNCTION
                  ? new Color(0x00E5FF)
                  : semantic == TokenSemantic.CONSTANT
                      ? new Color(0x39FF88)
                      : semantic == TokenSemantic.STRING
                          ? new Color(0xFCEE0A)
                          : semantic == TokenSemantic.TYPE
                              ? new Color(0xC77DFF)
                              : semantic == TokenSemantic.TEXT
                                  ? new Color(0xE4E1F5)
                                  : semantic == TokenSemantic.PARAMETER
                                      ? new Color(0xFF9EC7)
                                      : semantic == TokenSemantic.NUMBER
                                          ? new Color(0xFF7B54)
                                          : semantic == TokenSemantic.ANNOTATION
                                              ? new Color(0x8C7BFF)
                                              : semantic == TokenSemantic.ERROR
                                                  ? new Color(0xFF3B3B)
                                                  : new Color(0xFFB000);
      assertTrue(semantic + " contrast", contrast(single.getRGB() & 0xFFFFFF, background) >= 4.5);
    }
    assertTrue("comment contrast", contrast(0x6C6590, background) >= 3.0);
    for (List<Color> stops :
        List.of(
            NeonOverdriveEffects.stopsFor(TokenSemantic.KEYWORD),
            NeonOverdriveEffects.stopsFor(TokenSemantic.FUNCTION),
            NeonOverdriveEffects.stopsFor(TokenSemantic.CONSTANT),
            NeonOverdriveEffects.stopsFor(TokenSemantic.STRING),
            NeonOverdriveEffects.stopsFor(TokenSemantic.TYPE))) {
      for (Color stop : stops) {
        assertTrue("gradient stop " + stop, contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
  }

  public void testGlowRgbaAndExcludedSemanticKindsAreExact() {
    assertEquals(
        new Color(0xFF, 0x2E, 0x97, 0xB3), NeonOverdriveEffects.glowColor(TokenSemantic.KEYWORD));
    assertEquals(
        new Color(0x00, 0xE5, 0xFF, 0x99), NeonOverdriveEffects.glowColor(TokenSemantic.FUNCTION));
    assertEquals(
        new Color(0xFC, 0xEE, 0x0A, 0x66), NeonOverdriveEffects.glowColor(TokenSemantic.STRING));
    assertEquals(
        new Color(0x39, 0xFF, 0x88, 0x80), NeonOverdriveEffects.glowColor(TokenSemantic.CONSTANT));
    assertEquals(
        new Color(0xC7, 0x7D, 0xFF, 0x80), NeonOverdriveEffects.glowColor(TokenSemantic.TYPE));
    assertEquals(
        new Color(0xFF, 0x3B, 0x3B, 0xB3), NeonOverdriveEffects.glowColor(TokenSemantic.ERROR));
    for (TokenSemantic semantic :
        List.of(
            TokenSemantic.TEXT,
            TokenSemantic.COMMENT,
            TokenSemantic.NUMBER,
            TokenSemantic.PARAMETER,
            TokenSemantic.ANNOTATION,
            TokenSemantic.WARNING)) {
      assertNull(semantic.toString(), NeonOverdriveEffects.glowColor(semantic));
      assertEquals(0, NeonOverdriveEffects.glowRadius(semantic));
    }
  }

  public void testGlowUsesGradientFirstStopRgbAndPreservesAlpha() {
    assertTrue(NeonOverdriveEffects.glowColor(TokenSemantic.KEYWORD, true) instanceof JBColor);
    assertEquals(
        new Color(0xFF, 0x2E, 0x97, 0xB3),
        NeonOverdriveEffects.glowColor(TokenSemantic.KEYWORD, true));
    assertEquals(
        new Color(0x00, 0xE5, 0xFF, 0x99),
        NeonOverdriveEffects.glowColor(TokenSemantic.FUNCTION, true));
    assertEquals(
        new Color(0x39, 0xFF, 0x88, 0x80),
        NeonOverdriveEffects.glowColor(TokenSemantic.CONSTANT, true));
  }
}
