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
import java.util.function.ToLongFunction;

final class GlowAtlas {
  private static final long MAX_MASK_BYTES = 32L << 20;
  private static final long MAX_COVERAGE_BYTES = 8L << 20;
  private static final float GAIN = 2.5f;
  private static final FontRenderContext OUTLINE_FRC = new FontRenderContext(null, true, true);

  record Mask(BufferedImage image, int dx, int dy) {
    long bytes() {
      return 4L * image.getWidth() * image.getHeight();
    }
  }

  private record Coverage(byte[] alpha, int width, int height, int dx, int dy) {
    long bytes() {
      return alpha.length;
    }
  }

  private record GlyphShape(Font font, int glyph, int scalePercent, int radius) {}

  private record Key(GlyphShape shape, int rgb) {}

  private static final Mask NO_MASK =
      new Mask(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), 0, 0);
  private static final Coverage NO_COVERAGE = new Coverage(new byte[0], 0, 0, 0, 0);

  private final Lru<Key, Mask> masks = new Lru<>(MAX_MASK_BYTES, Mask::bytes);
  private final Lru<GlyphShape, Coverage> coverages =
      new Lru<>(MAX_COVERAGE_BYTES, Coverage::bytes);

  static int padding(int radius) {
    return (int) Math.ceil(1.5 * radius) + 1;
  }

  Mask mask(CharSequence text, TextRuns.Run run, int index, double scale, int radius) {
    GlyphShape shape =
        new GlyphShape(
            run.font(), run.glyphs().getGlyphCode(index), (int) Math.round(scale * 100), radius);
    Key key = new Key(shape, run.color().getRGB() & 0xFFFFFF);
    Mask mask = masks.get(key);
    if (mask == null) {
      Coverage coverage = coverages.get(shape);
      if (coverage == null) {
        coverage =
            render(run.singleGlyph(text, index, OUTLINE_FRC).getGlyphOutline(0), scale, radius);
        coverages.put(shape, coverage);
      }
      mask = coverage == NO_COVERAGE ? NO_MASK : colorize(coverage, key.rgb());
      masks.put(key, mask);
    }
    return mask == NO_MASK ? null : mask;
  }

  void clear() {
    masks.clear();
    coverages.clear();
  }

  int size() {
    return masks.size();
  }

  long bytes() {
    return masks.bytes() + coverages.bytes();
  }

  private static Coverage render(Shape outline, double scale, int radius) {
    Shape device = AffineTransform.getScaleInstance(scale, scale).createTransformedShape(outline);
    Rectangle bounds = device.getBounds();
    if (bounds.isEmpty()) return NO_COVERAGE;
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

    byte[] glow = new byte[blurred.length];
    for (int i = 0; i < blurred.length; i++)
      glow[i] = (byte) Math.round(Math.clamp(blurred[i] * GAIN, 0f, 1f) * 255);
    return new Coverage(glow, width, height, bounds.x - kernelRadius, bounds.y - kernelRadius);
  }

  private static Mask colorize(Coverage coverage, int rgb) {
    int red = rgb >> 16 & 0xFF;
    int green = rgb >> 8 & 0xFF;
    int blue = rgb & 0xFF;
    byte[] alpha = coverage.alpha();
    int[] premultiplied = new int[alpha.length];
    for (int i = 0; i < alpha.length; i++) {
      int a = alpha[i] & 0xFF;
      premultiplied[i] =
          a << 24
              | (red * a + 127) / 255 << 16
              | (green * a + 127) / 255 << 8
              | (blue * a + 127) / 255;
    }
    BufferedImage image =
        new BufferedImage(coverage.width(), coverage.height(), BufferedImage.TYPE_INT_ARGB_PRE);
    image.getRaster().setDataElements(0, 0, coverage.width(), coverage.height(), premultiplied);
    return new Mask(image, coverage.dx(), coverage.dy());
  }

  private static final class Lru<K, V> {
    private final LinkedHashMap<K, V> entries = new LinkedHashMap<>(512, 0.75f, true);
    private final long maxBytes;
    private final ToLongFunction<V> sizeOf;
    private long bytes;

    Lru(long maxBytes, ToLongFunction<V> sizeOf) {
      this.maxBytes = maxBytes;
      this.sizeOf = sizeOf;
    }

    V get(K key) {
      return entries.get(key);
    }

    void put(K key, V value) {
      entries.put(key, value);
      bytes += sizeOf.applyAsLong(value);
      Iterator<Map.Entry<K, V>> iterator = entries.entrySet().iterator();
      while (bytes > maxBytes && iterator.hasNext()) {
        bytes -= sizeOf.applyAsLong(iterator.next().getValue());
        iterator.remove();
      }
    }

    void clear() {
      entries.clear();
      bytes = 0;
    }

    int size() {
      return entries.size();
    }

    long bytes() {
      return bytes;
    }
  }
}
