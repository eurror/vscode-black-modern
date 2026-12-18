package io.github.eurror.vscodeblackmodern.effects;

final class GaussianBlur {
  private GaussianBlur() {}

  static float[] blur(float[] source, int width, int height, double sigma, int radius) {
    if (radius <= 0 || sigma <= 0) return source.clone();
    float[] kernel = kernel(sigma, radius);
    float[] horizontal = new float[source.length];
    for (int y = 0; y < height; y++) {
      int row = y * width;
      for (int x = 0; x < width; x++) {
        float sum = 0;
        int from = Math.max(-radius, -x);
        int to = Math.min(radius, width - 1 - x);
        for (int k = from; k <= to; k++) sum += source[row + x + k] * kernel[k + radius];
        horizontal[row + x] = sum;
      }
    }
    float[] result = new float[source.length];
    for (int y = 0; y < height; y++) {
      int from = Math.max(-radius, -y);
      int to = Math.min(radius, height - 1 - y);
      for (int x = 0; x < width; x++) {
        float sum = 0;
        for (int k = from; k <= to; k++)
          sum += horizontal[(y + k) * width + x] * kernel[k + radius];
        result[y * width + x] = sum;
      }
    }
    return result;
  }

  private static float[] kernel(double sigma, int radius) {
    float[] kernel = new float[2 * radius + 1];
    double twoSigmaSquared = 2 * sigma * sigma;
    double total = 0;
    for (int i = -radius; i <= radius; i++) {
      double value = Math.exp(-(i * i) / twoSigmaSquared);
      kernel[i + radius] = (float) value;
      total += value;
    }
    for (int i = 0; i < kernel.length; i++) kernel[i] = (float) (kernel[i] / total);
    return kernel;
  }
}
