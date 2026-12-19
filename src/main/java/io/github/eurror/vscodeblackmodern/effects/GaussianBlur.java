package io.github.eurror.vscodeblackmodern.effects;

final class GaussianBlur {
  private static final double MIN_BOX_SIGMA = 2;
  private static final int BOXES = 3;

  private GaussianBlur() {}

  static float[] blur(float[] source, int width, int height, double sigma, int radius) {
    if (radius <= 0 || sigma <= 0) return source.clone();
    return sigma < MIN_BOX_SIGMA
        ? exact(source, width, height, sigma, radius)
        : boxes(source, width, height, sigma);
  }

  private static float[] exact(float[] source, int width, int height, double sigma, int radius) {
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

  private static float[] boxes(float[] source, int width, int height, double sigma) {
    float[] image = source.clone();
    float[] scratch = new float[source.length];
    for (int boxRadius : boxRadii(sigma)) {
      box(image, scratch, height, width, width, 1, boxRadius);
      box(scratch, image, width, height, 1, width, boxRadius);
    }
    return image;
  }

  static int[] boxRadii(double sigma) {
    double variance = 12 * sigma * sigma;
    int lower = (int) Math.floor(Math.sqrt(variance / BOXES + 1));
    if (lower % 2 == 0) lower--;
    int upper = lower + 2;
    long lowerCount =
        Math.round(
            (variance - BOXES * lower * lower - 4.0 * BOXES * lower - 3 * BOXES)
                / (-4.0 * lower - 4));
    int[] radii = new int[BOXES];
    for (int i = 0; i < BOXES; i++) radii[i] = ((i < lowerCount ? lower : upper) - 1) / 2;
    return radii;
  }

  private static void box(
      float[] source, float[] target, int lines, int length, int lineStride, int step, int radius) {
    float scale = 1f / (2 * radius + 1);
    for (int line = 0; line < lines; line++) {
      int base = line * lineStride;
      float sum = 0;
      for (int i = 0; i < Math.min(radius, length); i++) sum += source[base + i * step];
      for (int i = 0; i < length; i++) {
        if (i + radius < length) sum += source[base + (i + radius) * step];
        if (i - radius - 1 >= 0) sum -= source[base + (i - radius - 1) * step];
        target[base + i * step] = sum * scale;
      }
    }
  }
}
