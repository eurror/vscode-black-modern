package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.ImageUtil;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import org.jetbrains.annotations.Nullable;

record GlowMask(BufferedImage image, int dx, int dy, int left, int top, int right, int bottom) {
  private static final int MAX_RASTER_DIMENSION = 2048;
  private static final long MAX_RASTER_PIXELS = 1L << 20;
  private static final float GAIN = 2.5f;

  GlowMask(BufferedImage image, int dx, int dy) {
    this(image, dx, dy, 0, 0, image.getWidth(), image.getHeight());
  }

  static int kernelRadius(int radius, double scale) {
    return (int) Math.ceil(1.5 * radius * scale);
  }

  static @Nullable GlowMask render(Shape outline, double scale, int radius, int argb) {
    int padding = kernelRadius(radius, scale);
    if (!safeRaster(outline.getBounds2D(), scale, padding)) return null;
    Shape device = AffineTransform.getScaleInstance(scale, scale).createTransformedShape(outline);
    Rectangle bounds = device.getBounds();
    if (bounds.isEmpty()) return null;
    bounds.grow(padding, padding);
    float[] alpha = coverage(device, bounds);
    float[] blurred =
        GaussianBlur.blur(alpha, bounds.width, bounds.height, radius * scale / 2, padding);
    return colorize(blurred, bounds, argb);
  }

  private static boolean safeRaster(Rectangle2D bounds, double scale, int padding) {
    if (!Double.isFinite(bounds.getX()) || !Double.isFinite(bounds.getY())) return false;
    double width = Math.ceil(bounds.getWidth() * scale) + 2.0 * padding + 2;
    double height = Math.ceil(bounds.getHeight() * scale) + 2.0 * padding + 2;
    return width > 0
        && height > 0
        && width <= MAX_RASTER_DIMENSION
        && height <= MAX_RASTER_DIMENSION
        && width * height <= MAX_RASTER_PIXELS;
  }

  private static float[] coverage(Shape device, Rectangle bounds) {
    BufferedImage coverage =
        ImageUtil.createImage(bounds.width, bounds.height, BufferedImage.TYPE_BYTE_GRAY);
    Graphics2D g = coverage.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(JBColor.WHITE);
      g.translate(-bounds.x, -bounds.y);
      g.fill(device);
    } finally {
      g.dispose();
    }
    byte[] pixels = ((DataBufferByte) coverage.getRaster().getDataBuffer()).getData();
    float[] alpha = new float[pixels.length];
    for (int i = 0; i < pixels.length; i++) alpha[i] = (pixels[i] & 0xFF) / 255f;
    return alpha;
  }

  private static @Nullable GlowMask colorize(float[] blurred, Rectangle bounds, int argb) {
    int opacity = argb >>> 24;
    int red = argb >> 16 & 0xFF;
    int green = argb >> 8 & 0xFF;
    int blue = argb & 0xFF;
    int[] premultiplied = new int[blurred.length];
    int left = bounds.width, right = 0, top = bounds.height, bottom = 0;
    for (int y = 0; y < bounds.height; y++) {
      for (int x = 0; x < bounds.width; x++) {
        int i = y * bounds.width + x;
        int coverage = Math.round(Math.clamp(blurred[i] * GAIN, 0f, 1f) * 255);
        int a = (coverage * opacity + 127) / 255;
        if (a == 0) continue;
        left = Math.min(left, x);
        right = Math.max(right, x + 1);
        top = Math.min(top, y);
        bottom = y + 1;
        premultiplied[i] =
            a << 24
                | (red * a + 127) / 255 << 16
                | (green * a + 127) / 255 << 8
                | (blue * a + 127) / 255;
      }
    }
    if (bottom == 0) return null;
    BufferedImage image =
        ImageUtil.createImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
    image.getRaster().setDataElements(0, 0, bounds.width, bounds.height, premultiplied);
    return new GlowMask(image, bounds.x, bounds.y, left, top, right, bottom);
  }

  boolean draw(Graphics2D g, Rectangle clip, int originX, int originY) {
    int x = originX + dx;
    int y = originY + dy;
    if (!clip.intersects(x + left, y + top, right - left, bottom - top)) return false;
    return g.drawImage(
        image, x + left, y + top, x + right, y + bottom, left, top, right, bottom, null);
  }

  long bytes() {
    return 4L * image.getWidth() * image.getHeight();
  }
}
