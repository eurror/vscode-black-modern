package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.diagnostic.Logger;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.ToLongFunction;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.jetbrains.annotations.TestOnly;

final class GlowAtlas {
  private static final Logger LOG = Logger.getInstance(GlowAtlas.class);
  private static final long MAX_MASK_BYTES = 32L << 20;
  private static final long MAX_COVERAGE_BYTES = 8L << 20;
  private static final int MAX_CACHE_ENTRIES = 16_384;
  private static final int MAX_PENDING = 128;
  private static final long MAX_QUEUE_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
  private static final int MAX_RASTER_DIMENSION = 2048;
  private static final long MAX_RASTER_PIXELS = 1L << 20;
  private static final int REPAINT_DELAY_MS = 25;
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
  static final Mask PENDING =
      new Mask(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), 0, 0);
  private static final Coverage NO_COVERAGE = new Coverage(new byte[0], 0, 0, 0, 0);

  private final Lru<Key, Mask> masks = new Lru<>(MAX_MASK_BYTES, Mask::bytes);
  private final Lru<GlyphShape, Coverage> coverages =
      new Lru<>(MAX_COVERAGE_BYTES, Coverage::bytes);
  private final Set<Key> pending = new HashSet<>();
  private final Map<JComponent, Rectangle> waiting = new WeakHashMap<>();
  private final AtomicBoolean repaintScheduled = new AtomicBoolean();
  private final ThreadPoolExecutor executor;
  private final Timer repaintTimer = new Timer(REPAINT_DELAY_MS, event -> repaintWaiting());
  private long generation;
  private boolean closed;

  GlowAtlas() {
    this(
        new ThreadPoolExecutor(
            1,
            1,
            30,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(MAX_PENDING),
            task -> {
              Thread thread = new Thread(task, "VSCode Cyberpunk Glow");
              thread.setDaemon(true);
              return thread;
            }));
  }

  GlowAtlas(ThreadPoolExecutor executor) {
    this.executor = executor;
    executor.allowCoreThreadTimeOut(true);
    repaintTimer.setRepeats(false);
  }

  static int padding(int radius) {
    return (int) Math.ceil(1.5 * radius) + 1;
  }

  synchronized Mask mask(CharSequence text, TextRuns.Run run, int index, double scale, int radius) {
    if (closed || !Double.isFinite(scale) || scale <= 0) return null;
    GlyphShape shape =
        new GlyphShape(
            run.font(), run.glyphs().getGlyphCode(index), (int) Math.round(scale * 100), radius);
    Key key = new Key(shape, run.color().getRGB() & 0xFFFFFF);
    Mask mask = masks.get(key);
    if (mask != null) return mask == NO_MASK ? null : mask;
    if (pending.contains(key) || pending.size() >= MAX_PENDING) return PENDING;
    GlyphVector glyphs = run.glyphs();
    int from = run.start() + glyphs.getGlyphCharIndex(index);
    int to =
        index + 1 < glyphs.getNumGlyphs()
            ? run.start() + glyphs.getGlyphCharIndex(index + 1)
            : run.end();
    String chars = from < to ? text.subSequence(from, to).toString() : "";
    long requestedGeneration = generation;
    long queuedAt = System.nanoTime();
    pending.add(key);
    try {
      executor.execute(() -> renderMask(key, chars, scale, requestedGeneration, queuedAt));
    } catch (RejectedExecutionException ignored) {
      pending.remove(key);
    }
    return PENDING;
  }

  synchronized void clear() {
    generation++;
    executor.getQueue().clear();
    pending.clear();
    masks.clear();
    coverages.clear();
    waiting.clear();
  }

  synchronized void close() {
    closed = true;
    clear();
    executor.shutdownNow();
    repaintTimer.stop();
  }

  @TestOnly
  synchronized boolean hasPending() {
    return !pending.isEmpty();
  }

  @TestOnly
  synchronized Rectangle pendingRepaint(JComponent component) {
    Rectangle region = waiting.get(component);
    return region == null ? null : new Rectangle(region);
  }

  synchronized void repaintWhenReady(JComponent component, Rectangle clip) {
    if (closed) return;
    waiting.merge(component, new Rectangle(clip), Rectangle::union);
  }

  synchronized int size() {
    return masks.size();
  }

  synchronized long bytes() {
    return masks.bytes() + coverages.bytes();
  }

  private void renderMask(
      Key key, String chars, double scale, long requestedGeneration, long queuedAt) {
    Coverage coverage;
    synchronized (this) {
      if (closed || generation != requestedGeneration) return;
      if (System.nanoTime() - queuedAt > MAX_QUEUE_NANOS) {
        // Retry on repaint instead of rasterizing a potentially obsolete viewport.
        pending.remove(key);
        scheduleRepaint();
        return;
      }
      coverage = coverages.get(key.shape());
    }
    Mask mask;
    try {
      if (coverage == null) {
        Font font = key.shape().font();
        GlyphVector glyphs = font.createGlyphVector(OUTLINE_FRC, chars);
        if (glyphs.getNumGlyphs() != 1 || glyphs.getGlyphCode(0) != key.shape().glyph())
          glyphs = font.createGlyphVector(OUTLINE_FRC, new int[] {key.shape().glyph()});
        Shape outline = glyphs.getGlyphOutline(0);
        coverage = safeRaster(outline.getBounds2D(), scale, key.shape().radius())
            ? render(outline, scale, key.shape().radius())
            : NO_COVERAGE;
      }
      mask = coverage == NO_COVERAGE ? NO_MASK : colorize(coverage, key.rgb());
    } catch (RuntimeException exception) {
      LOG.warn("Unable to render glow mask", exception);
      coverage = NO_COVERAGE;
      mask = NO_MASK;
    }
    synchronized (this) {
      if (closed || generation != requestedGeneration) return;
      coverages.put(key.shape(), coverage);
      masks.put(key, mask);
      pending.remove(key);
    }
    scheduleRepaint();
  }

  private static boolean safeRaster(Rectangle2D bounds, double scale, int radius) {
    if (!Double.isFinite(bounds.getX())
        || !Double.isFinite(bounds.getY())
        || !Double.isFinite(bounds.getWidth())
        || !Double.isFinite(bounds.getHeight())) return false;
    double padding = Math.ceil(1.5 * radius * scale);
    double width = Math.ceil(bounds.getWidth() * scale) + 2 * padding + 2;
    double height = Math.ceil(bounds.getHeight() * scale) + 2 * padding + 2;
    return width > 0
        && height > 0
        && width <= MAX_RASTER_DIMENSION
        && height <= MAX_RASTER_DIMENSION
        && width * height <= MAX_RASTER_PIXELS;
  }

  private void scheduleRepaint() {
    if (!repaintScheduled.compareAndSet(false, true)) return;
    SwingUtilities.invokeLater(
        () -> {
          synchronized (this) {
            if (closed) {
              repaintScheduled.set(false);
              return;
            }
          }
          repaintTimer.restart();
        });
  }

  private void repaintWaiting() {
    Map<JComponent, Rectangle> ready;
    synchronized (this) {
      ready = new LinkedHashMap<>(waiting);
      waiting.clear();
      repaintScheduled.set(false);
    }
    ready.forEach(JComponent::repaint);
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
      V previous = entries.put(key, value);
      if (previous != null) bytes -= sizeOf.applyAsLong(previous);
      bytes += sizeOf.applyAsLong(value);
      Iterator<Map.Entry<K, V>> iterator = entries.entrySet().iterator();
      while ((bytes > maxBytes || entries.size() > MAX_CACHE_ENTRIES) && iterator.hasNext()) {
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
