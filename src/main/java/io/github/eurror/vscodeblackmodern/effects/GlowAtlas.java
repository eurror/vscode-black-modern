package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.util.ui.ImageUtil;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.Serial;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.jetbrains.annotations.TestOnly;
import org.jspecify.annotations.NonNull;

final class GlowAtlas {
  static final int MAX_WORD_GLYPHS = 32;
  static final GlowMask PENDING =
      new GlowMask(ImageUtil.createImage(1, 1, BufferedImage.TYPE_INT_ARGB), 0, 0);
  private static final Logger LOG = Logger.getInstance(GlowAtlas.class);
  private static final long MAX_MASK_BYTES = 64L << 20;
  private static final int MAX_CACHE_ENTRIES = 16_384;
  private static final int MAX_PENDING = 256;
  private static final long MAX_QUEUE_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
  private static final int REPAINT_DELAY_MS = 25;
  private static final FontRenderContext OUTLINE_FRC = new FontRenderContext(null, true, true);
  private static final GlowMask NO_MASK =
      new GlowMask(ImageUtil.createImage(1, 1, BufferedImage.TYPE_INT_ARGB), 0, 0);
  private final SequencedMap<Key, GlowMask> masks = new LinkedHashMap<>(512, 0.75f, true);
  private final Set<Key> pending = new HashSet<>();
  private final Key[] probes = new Key[MAX_WORD_GLYPHS + 1];
  private final Map<JComponent, Rectangle> waiting = new WeakHashMap<>();
  private final AtomicBoolean repaintScheduled = new AtomicBoolean();
  private final ThreadPoolExecutor executor;
  private final Timer repaintTimer = new Timer(REPAINT_DELAY_MS, _ -> repaintWaiting());
  private long bytes;
  private long generation;
  private boolean closed;

  GlowAtlas() {
    this(
        new ThreadPoolExecutor(
            1,
            1,
            30,
            TimeUnit.SECONDS,
            new NewestFirstQueue(MAX_PENDING),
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
    return GlowMask.kernelRadius(radius, 1) + 1;
  }

  private static Shape outline(Key key, String chars, double scale) {
    GlyphVector vector = key.font.createGlyphVector(OUTLINE_FRC, chars);
    if (!Arrays.equals(vector.getGlyphCodes(0, vector.getNumGlyphs(), null), key.glyphs))
      vector = key.font.createGlyphVector(OUTLINE_FRC, key.glyphs);
    for (int i = 0; i < key.glyphs.length; i++) {
      vector.setGlyphPosition(
          i, new Point2D.Double(key.positions[2 * i] / scale, key.positions[2 * i + 1] / scale));
    }
    return vector.getOutline();
  }

  synchronized GlowMask word(
      CharSequence text, TextRuns.Run run, int from, int to, double scale, int radius, int argb) {
    if (closed || !Double.isFinite(scale) || scale <= 0 || from >= to) return null;
    GlyphVector glyphs = run.glyphs();
    int count = to - from;
    Key key = count <= MAX_WORD_GLYPHS ? probe(count) : new Key(count);
    key.prepare(run, from, scale, radius, argb);
    GlowMask mask = masks.get(key);
    if (mask != null) return mask == NO_MASK ? null : mask;
    if (pending.contains(key) || pending.size() >= MAX_PENDING) return PENDING;
    // Transfer ownership before publishing. Pending and cached keys are never reused as probes.
    if (count <= MAX_WORD_GLYPHS) probes[count] = null;
    int charFrom = run.start() + glyphs.getGlyphCharIndex(from);
    int charTo =
        to < glyphs.getNumGlyphs() ? run.start() + glyphs.getGlyphCharIndex(to) : run.end();
    String chars = charFrom < charTo ? text.subSequence(charFrom, charTo).toString() : "";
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

  private Key probe(int count) {
    if (probes[count] == null) probes[count] = new Key(count);
    return probes[count];
  }

  synchronized void clear() {
    generation++;
    executor.getQueue().clear();
    pending.clear();
    Arrays.fill(probes, null);
    masks.clear();
    bytes = 0;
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
    return bytes;
  }

  private void renderMask(
      Key key, String chars, double scale, long requestedGeneration, long queuedAt) {
    synchronized (this) {
      if (closed || generation != requestedGeneration) return;
      if (System.nanoTime() - queuedAt > MAX_QUEUE_NANOS) {
        pending.remove(key);
        scheduleRepaint();
        return;
      }
    }
    GlowMask mask;
    try {
      Shape outline = outline(key, chars, scale);
      mask = GlowMask.render(outline, scale, key.radius, key.argb);
      if (mask == null) mask = NO_MASK;
    } catch (RuntimeException exception) {
      LOG.warn("Unable to render glow mask", exception);
      mask = NO_MASK;
    }
    synchronized (this) {
      if (closed || generation != requestedGeneration) return;
      put(key, mask);
      pending.remove(key);
    }
    scheduleRepaint();
  }

  private void put(Key key, GlowMask mask) {
    GlowMask previous = masks.put(key, mask);
    if (previous != null) bytes -= previous.bytes();
    bytes += mask.bytes();
    while (bytes > MAX_MASK_BYTES || masks.size() > MAX_CACHE_ENTRIES) {
      bytes -= masks.pollFirstEntry().getValue().bytes();
    }
  }

  private void scheduleRepaint() {
    if (!repaintScheduled.compareAndSet(false, true)) return;
    SwingUtilities.invokeLater(() -> {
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

  // The pending set and the atlas share this key. Hash the glyph arrays once, by content.
  private static final class Key {
    private Font font;
    private final int[] glyphs;
    private final int[] positions;
    private int argb;
    private int scalePercent;
    private int radius;
    private int hash;

    Key(int count) {
      glyphs = new int[count];
      positions = new int[2 * count];
    }

    void prepare(TextRuns.Run run, int from, double scale, int radius, int argb) {
      font = run.font();
      run.glyphs().getGlyphCodes(from, glyphs.length, glyphs);
      float[] points = run.positions();
      int origin = 2 * from;
      for (int i = 0; i < positions.length; i += 2) {
        positions[i] = (int) Math.round((points[origin + i] - points[origin]) * scale);
        positions[i + 1] = (int) Math.round((points[origin + i + 1] - points[origin + 1]) * scale);
      }
      this.argb = argb;
      scalePercent = (int) Math.round(scale * 100);
      this.radius = radius;
      int h = font.hashCode();
      h = 31 * h + Arrays.hashCode(glyphs);
      h = 31 * h + Arrays.hashCode(positions);
      h = 31 * h + argb;
      h = 31 * h + scalePercent;
      this.hash = 31 * h + radius;
    }

    @Override
    public boolean equals(Object o) {
      return o instanceof Key key
          && hash == key.hash
          && argb == key.argb
          && scalePercent == key.scalePercent
          && radius == key.radius
          && Arrays.equals(glyphs, key.glyphs)
          && Arrays.equals(positions, key.positions)
          && font.equals(key.font);
    }

    @Override
    public int hashCode() {
      return hash;
    }
  }

  private static final class NewestFirstQueue extends LinkedBlockingDeque<Runnable> {
    @Serial private static final long serialVersionUID = 1L;

    NewestFirstQueue(int capacity) {
      super(capacity);
    }

    @Override
    public boolean offer(@NonNull Runnable task) {
      return offerFirst(task);
    }
  }
}
