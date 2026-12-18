package io.github.eurror.vscodeblackmodern.effects;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class GlowAtlas {
  private static final long MAX_BYTES = 32L << 20;
  private static final float GAIN = 2.5f;
  private static final FontRenderContext OUTLINE_FRC = new FontRenderContext(null, true, true);

  record Mask(BufferedImage image, int dx, int dy) {
    long bytes() {
      return 4L * image.getWidth() * image.getHeight();
    }
  }

  private record Key(Font font, int glyph, int rgb, int scalePercent, int radius) {}

  private static final Mask NO_MASK =
      new Mask(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), 0, 0);

  private final LinkedHashMap<Key, Mask> masks = new LinkedHashMap<>(512, 0.75f, true);
  private long bytes;

  static int padding(int radius) {
    return (int) Math.ceil(1.5 * radius) + 1;
  }

  Mask mask(Font font, int glyph, Color color, double scale, int radius) {
    Key key =
        new Key(font, glyph, color.getRGB() & 0xFFFFFF, (int) Math.round(scale * 100), radius);
    Mask mask = masks.get(key);
    if (mask == null) {
      mask = render(font, glyph, key.rgb(), scale, radius);
      masks.put(key, mask);
      bytes += mask.bytes();
      evict();
    }
    return mask == NO_MASK ? null : mask;
  }

  void clear() {
    masks.clear();
    bytes = 0;
  }

  int size() {
    return masks.size();
  }

  long bytes() {
    return bytes;
  }

  private void evict() {
    Iterator<Map.Entry<Key, Mask>> iterator = masks.entrySet().iterator();
    while (bytes > MAX_BYTES && iterator.hasNext()) {
      bytes -= iterator.next().getValue().bytes();
      iterator.remove();
    }
  }

  private static Mask render(Font font, int glyph, int rgb, double scale, int radius) {
    Shape outline = font.createGlyphVector(OUTLINE_FRC, new int[] {glyph}).getGlyphOutline(0);
    Shape device = AffineTransform.getScaleInstance(scale, scale).createTransformedShape(outline);
    Rectangle bounds = device.getBounds();
    if (bounds.isEmpty()) return NO_MASK;
    double sigma = radius * scale / 2;
    int kernelRadius = (int) Math.ceil(3 * sigma);
    int width = bounds.width + 2 * kernelRadius;
    int height = bounds.height + 2 * kernelRadius;

    BufferedImage coverage = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
    Graphics2D g = coverage.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(Color.WHITE);
      g.translate(kernelRadius - bounds.x, kernelRadius - bounds.y);
      g.fill(device);
    } finally {
      g.dispose();
    }

    byte[] pixels = ((DataBufferByte) coverage.getRaster().getDataBuffer()).getData();
    float[] alpha = new float[pixels.length];
    for (int i = 0; i < pixels.length; i++) alpha[i] = (pixels[i] & 0xFF) / 255f;
    float[] blurred = GaussianBlur.blur(alpha, width, height, sigma, kernelRadius);

    int[] argb = new int[blurred.length];
    for (int i = 0; i < blurred.length; i++) {
      int a = Math.round(Math.min(1f, blurred[i] * GAIN) * 255);
      argb[i] = a << 24 | rgb;
    }
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
    image.setRGB(0, 0, width, height, argb, 0, width);
    return new Mask(image, bounds.x - kernelRadius, bounds.y - kernelRadius);
  }
}
