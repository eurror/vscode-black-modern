package io.github.eurror.vscodeblackmodern.effects;

import junit.framework.TestCase;

public class GaussianBlurTest extends TestCase {
  public void testBlurredImpulseKeepsMassSpreadAndSupport() {
    for (double sigma = 0.5; sigma <= 18; sigma += 0.5) {
      int radius = (int) Math.ceil(3 * sigma);
      int size = 2 * radius + 1;
      float[] impulse = new float[size * size];
      impulse[radius * size + radius] = 1;
      float[] blurred = GaussianBlur.blur(impulse, size, size, sigma, radius);

      double mass = 0;
      double variance = 0;
      for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
          double value = blurred[y * size + x];
          assertTrue("negative value at sigma " + sigma, value > -1e-6);
          mass += value;
          variance += value * (x - radius) * (x - radius);
        }
      }
      assertEquals("mass at sigma " + sigma, 1, mass, 1e-3);
      assertEquals("variance at sigma " + sigma, sigma * sigma, variance, 0.2 * sigma * sigma);
    }
  }

  public void testBoxesFitIntoGaussianPadding() {
    for (double sigma = 2; sigma <= 18; sigma += 0.25) {
      int total = 0;
      for (int boxRadius : GaussianBlur.boxRadii(sigma)) total += boxRadius;
      assertTrue("boxes overflow padding at sigma " + sigma, total <= Math.ceil(3 * sigma));
    }
  }
}
