package io.github.eurror.vscodeblackmodern.effects;

import java.awt.Color;
import java.util.List;
import junit.framework.TestCase;

public class NeonOverdriveEffectsTest extends TestCase {
  public void testNamedGradientsHaveExactStops() {
    assertStops(NeonOverdriveEffects.Semantic.KEYWORD, "FF2E97", "FF8A3D");
    assertStops(NeonOverdriveEffects.Semantic.FUNCTION, "00E5FF", "B48CFF");
    assertStops(NeonOverdriveEffects.Semantic.CONSTANT, "39FF88", "FCEE0A");
    assertStops(NeonOverdriveEffects.Semantic.STRING, "FCEE0A", "FF9E40");
    assertStops(NeonOverdriveEffects.Semantic.TYPE, "C77DFF", "FF5CC8");
  }

  public void testGradientNamesMapToSemanticKinds() {
    assertEquals("Synthwave", NeonOverdriveEffects.gradientName(NeonOverdriveEffects.Semantic.KEYWORD));
    assertEquals("Ice Hack", NeonOverdriveEffects.gradientName(NeonOverdriveEffects.Semantic.FUNCTION));
    assertEquals("Toxic", NeonOverdriveEffects.gradientName(NeonOverdriveEffects.Semantic.CONSTANT));
    assertEquals("Voltage", NeonOverdriveEffects.gradientName(NeonOverdriveEffects.Semantic.STRING));
    assertEquals("Plasma", NeonOverdriveEffects.gradientName(NeonOverdriveEffects.Semantic.TYPE));
  }

  public void testEverySyntaxAndGradientStopMeetsContrast() {
    int background = 0x0D0B1A;
    for (NeonOverdriveEffects.Semantic semantic :
        List.of(
            NeonOverdriveEffects.Semantic.KEYWORD,
            NeonOverdriveEffects.Semantic.FUNCTION,
            NeonOverdriveEffects.Semantic.CONSTANT,
            NeonOverdriveEffects.Semantic.STRING,
            NeonOverdriveEffects.Semantic.TYPE,
            NeonOverdriveEffects.Semantic.TEXT,
            NeonOverdriveEffects.Semantic.PARAMETER,
            NeonOverdriveEffects.Semantic.NUMBER,
            NeonOverdriveEffects.Semantic.ANNOTATION,
            NeonOverdriveEffects.Semantic.ERROR,
            NeonOverdriveEffects.Semantic.WARNING)) {
      Color single =
          semantic == NeonOverdriveEffects.Semantic.KEYWORD
              ? new Color(0xFF2E97)
              : semantic == NeonOverdriveEffects.Semantic.FUNCTION
                  ? new Color(0x00E5FF)
                  : semantic == NeonOverdriveEffects.Semantic.CONSTANT
                      ? new Color(0x39FF88)
                      : semantic == NeonOverdriveEffects.Semantic.STRING
                          ? new Color(0xFCEE0A)
                          : semantic == NeonOverdriveEffects.Semantic.TYPE
                              ? new Color(0xC77DFF)
                              : semantic == NeonOverdriveEffects.Semantic.TEXT
                                  ? new Color(0xE4E1F5)
                                  : semantic == NeonOverdriveEffects.Semantic.PARAMETER
                                      ? new Color(0xFF9EC7)
                                      : semantic == NeonOverdriveEffects.Semantic.NUMBER
                                          ? new Color(0xFF7B54)
                                          : semantic == NeonOverdriveEffects.Semantic.ANNOTATION
                                              ? new Color(0x8C7BFF)
                                              : semantic == NeonOverdriveEffects.Semantic.ERROR
                                                  ? new Color(0xFF3B3B)
                                                  : new Color(0xFFB000);
      assertTrue(
          semantic + " contrast",
          contrast(single.getRGB() & 0xFFFFFF, background) >= 4.5);
    }
    assertTrue(
        "comment contrast",
        contrast(0x6C6590, background) >= 3.0);
    for (List<Color> stops : List.of(
        NeonOverdriveEffects.stopsFor(NeonOverdriveEffects.Semantic.KEYWORD),
        NeonOverdriveEffects.stopsFor(NeonOverdriveEffects.Semantic.FUNCTION),
        NeonOverdriveEffects.stopsFor(NeonOverdriveEffects.Semantic.CONSTANT),
        NeonOverdriveEffects.stopsFor(NeonOverdriveEffects.Semantic.STRING),
        NeonOverdriveEffects.stopsFor(NeonOverdriveEffects.Semantic.TYPE))) {
      for (Color stop : stops) {
        assertTrue(
            "gradient stop " + stop,
            contrast(stop.getRGB() & 0xFFFFFF, background) >= 4.5);
      }
    }
  }

  public void testGlowRgbaAndExcludedSemanticKindsAreExact() {
    assertEquals(
        new Color(0xFF, 0x2E, 0x97, 0xB3),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.KEYWORD));
    assertEquals(
        new Color(0x00, 0xE5, 0xFF, 0x99),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.FUNCTION));
    assertEquals(
        new Color(0xFC, 0xEE, 0x0A, 0x66),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.STRING));
    assertEquals(
        new Color(0x39, 0xFF, 0x88, 0x80),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.CONSTANT));
    assertEquals(
        new Color(0xC7, 0x7D, 0xFF, 0x80),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.TYPE));
    assertEquals(
        new Color(0xFF, 0x3B, 0x3B, 0xB3),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.ERROR));
    for (NeonOverdriveEffects.Semantic semantic :
        List.of(
            NeonOverdriveEffects.Semantic.TEXT,
            NeonOverdriveEffects.Semantic.COMMENT,
            NeonOverdriveEffects.Semantic.NUMBER,
            NeonOverdriveEffects.Semantic.PARAMETER,
            NeonOverdriveEffects.Semantic.ANNOTATION,
            NeonOverdriveEffects.Semantic.WARNING)) {
      assertNull(semantic.toString(), NeonOverdriveEffects.glowColor(semantic));
      assertEquals(0, NeonOverdriveEffects.glowRadius(semantic));
    }
  }

  public void testGlowUsesGradientFirstStopRgbAndPreservesAlpha() {
    assertEquals(
        new Color(0xFF, 0x2E, 0x97, 0xB3),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.KEYWORD, true));
    assertEquals(
        new Color(0x00, 0xE5, 0xFF, 0x99),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.FUNCTION, true));
    assertEquals(
        new Color(0x39, 0xFF, 0x88, 0x80),
        NeonOverdriveEffects.glowColor(NeonOverdriveEffects.Semantic.CONSTANT, true));
  }

  private static void assertStops(
      NeonOverdriveEffects.Semantic semantic, String first, String second) {
    assertEquals(
        List.of(color(first), color(second)),
        NeonOverdriveEffects.stopsFor(semantic));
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
