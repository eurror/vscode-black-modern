package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.colors.EditorColors;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.testFramework.EditorTestUtil;
import com.intellij.testFramework.PlatformTestUtil;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import javax.swing.JComponent;

public class GlowAtlasTest extends EditorPaintTestCase {
  private static final int INK = 0xFFFFFFFF;

  private static GlowMask awaitMask(
      GlowAtlas atlas, TextRuns.Frame frame, TextRuns.Run run, int index, int radius) {
    return awaitMask(atlas, frame, run, index, radius, INK);
  }

  private static GlowMask awaitMask(
      GlowAtlas atlas, TextRuns.Frame frame, TextRuns.Run run, int index, int radius, int argb) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
    GlowMask mask;
    while ((mask = atlas.word(frame.text(), run, index, index + 1, 1, radius, argb))
        == GlowAtlas.PENDING) {
      assertTrue("glow mask timed out", System.nanoTime() < deadline);
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
    }
    return mask;
  }

  private static boolean hasInkNearby(
      BufferedImage image, Color background, int x, int y, int distance) {
    int backgroundRgb = background.getRGB() | 0xFF000000;
    for (int dy = -distance; dy <= distance; dy++) {
      for (int dx = -distance; dx <= distance; dx++) {
        int nx = x + dx;
        int ny = y + dy;
        if (nx < 0 || ny < 0 || nx >= image.getWidth() || ny >= image.getHeight()) continue;
        if (image.getRGB(nx, ny) != backgroundRgb) return true;
      }
    }
    return false;
  }

  public void testGlowStaysBehindTextAndWithinPadding() {
    EditorEx editor = createColoredEditor(CODE);
    Color background = editor.getBackgroundColor();
    BufferedImage plain =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage glowing =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.gradientEnabled = false;
              values.glowRadius = 6;
              values.glowOpacity = 100;
            });
    int padding = GlowAtlas.padding(6) + 1;
    int haloPixels = 0;
    for (int y = 0; y < plain.getHeight(); y++) {
      for (int x = 0; x < plain.getWidth(); x++) {
        if (plain.getRGB(x, y) == glowing.getRGB(x, y)) continue;
        assertTrue(
            "halo too far from text at " + x + "," + y,
            hasInkNearby(plain, background, x, y, padding));
        if (plain.getRGB(x, y) == (background.getRGB() | 0xFF000000)) haloPixels++;
      }
    }
    assertTrue("glow painted no halo pixels", haloPixels > 1000);
  }

  public void testGlowFollowsFallbackFontGlyphs() {
    EditorEx editor = createColoredEditor("日本語");
    Color background = editor.getBackgroundColor();
    BufferedImage plain =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage glowing =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.gradientEnabled = false;
              values.glowRadius = 6;
              values.glowOpacity = 100;
            });
    int padding = GlowAtlas.padding(6) + 1;
    int haloPixels = 0;
    for (int y = 0; y < plain.getHeight(); y++) {
      for (int x = 0; x < plain.getWidth(); x++) {
        if (plain.getRGB(x, y) == glowing.getRGB(x, y)) continue;
        assertTrue(
            "halo too far from text at " + x + "," + y,
            hasInkNearby(plain, background, x, y, padding));
        if (plain.getRGB(x, y) == (background.getRGB() | 0xFF000000)) haloPixels++;
      }
    }
    assertTrue("glow painted " + haloPixels + " halo pixels", haloPixels > 300);

    int radius = 6;
    int kernelRadius = (int) Math.ceil(3 * radius / 2.0);
    GlowAtlas atlas = new GlowAtlas();
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      for (TextRuns.Run run : frame.runs()) {
        for (int i = 0; i < run.glyphs().getNumGlyphs(); i++) {
          GlowMask mask = awaitMask(atlas, frame, run, i, radius);
          assertNotNull(mask);
          assertEquals(
              "glow mask width of glyph " + i,
              run.glyphs().getGlyphOutline(i).getBounds().width,
              mask.image().getWidth() - 2 * kernelRadius,
              1);
        }
      }
    } finally {
      g.dispose();
      atlas.close();
    }
  }

  public void testReusingLookupBuffersDoesNotChangeCachedWords() {
    TextRuns.Frame frame = visibleFrame(createColoredEditor("abc"), false);
    TextRuns.Run run = frame.runs().getFirst();
    GlowAtlas atlas = new GlowAtlas();
    try {
      GlowMask first = awaitMask(atlas, frame, run, 0, 6);
      GlowMask second = awaitMask(atlas, frame, run, 1, 6);
      assertNotSame(first, second);
      assertSame(first, awaitMask(atlas, frame, run, 0, 6));
      assertNotNull(awaitMask(atlas, frame, run, 2, 6));
      assertSame(second, awaitMask(atlas, frame, run, 1, 6));
      assertSame(first, awaitMask(atlas, frame, run, 0, 6));
      assertEquals(3, atlas.size());
    } finally {
      atlas.close();
    }
  }

  public void testRecolorBoundsCoverAllChangedPixelsAtDoubleScale() {
    String text = "function alpha() { return computeValue(argument); }";
    EditorEx editor = createColoredEditor(text);
    editor.getColorsScheme().setUseLigatures(false);
    int from = text.indexOf("Value");
    int to = from + 3;
    BufferedImage before = paintWith(editor, 2, values -> values.allSchemes = true);
    Rectangle strip = new Rectangle(0, 0, WIDTH, HEIGHT);
    Rectangle dirty = EditorEffects.recolorBounds(editor, from, to, GlowAtlas.padding(6), strip);
    assertTrue(dirty.width < strip.width);
    TextAttributes attrs = new TextAttributes();
    attrs.setForegroundColor(Color.ORANGE);
    editor
        .getMarkupModel()
        .addRangeHighlighter(
            from, to, HighlighterLayer.SYNTAX + 2, attrs, HighlighterTargetArea.EXACT_RANGE);
    BufferedImage after = paintWith(editor, 2, values -> values.allSchemes = true);
    assertTrue(countDifferent(before, after) > 0);
    paintInto(editor, before, 2, dirty);
    assertEquals(0, countDifferent(before, after));
    addInlay(editor, from);
    assertEquals(strip, EditorEffects.recolorBounds(editor, from, to, GlowAtlas.padding(6), strip));
  }

  public void testGlowRasterizesWordsOnlyAndSkipsWhitespace() {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
    });
    EditorEx editor = createEditor("alpha    beta\t\tgamma   delta\n", EditorKind.MAIN_EDITOR);
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    RangeHighlighter highlighter = effectHighlighters(editor).getFirst();
    GlowAtlas atlas = new GlowAtlas();
    GlowRenderer renderer =
        new GlowRenderer(EffectsSettings.getInstance(), atlas, new SharedFrame());
    BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    try {
      g.setClip(0, 0, WIDTH, HEIGHT);
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
      do {
        renderer.paint(editor, highlighter, g);
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
        assertTrue("glow rendering timed out", System.nanoTime() < deadline);
      } while (atlas.hasPending() || atlas.size() == 0);
      assertEquals(4, atlas.size());
    } finally {
      g.dispose();
      atlas.close();
    }
  }

  public void testAtlasPreservesTintAndOpacityForTheSameGlyph() {
    TextRuns.Frame frame = visibleFrame(createColoredEditor("alpha"), false);
    TextRuns.Run run = frame.runs().getFirst();
    GlowAtlas atlas = new GlowAtlas();
    try {
      BufferedImage coverage = awaitMask(atlas, frame, run, 0, 12).image();
      int width = coverage.getWidth();
      int height = coverage.getHeight();
      for (int tint : new int[] {0xB3FF2E97, 0x26FF2E97, 0x2600E5FF}) {
        BufferedImage expected = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
          for (int x = 0; x < width; x++) {
            int alpha = ((coverage.getRGB(x, y) >>> 24) * (tint >>> 24) + 127) / 255;
            expected.setRGB(x, y, (alpha << 24) | (tint & 0xFFFFFF));
          }
        }
        BufferedImage actual = awaitMask(atlas, frame, run, 0, 12, tint).image();
        assertEquals(0, countDifferent(overBackground(expected), overBackground(actual)));
      }
    } finally {
      atlas.close();
    }
  }

  private static BufferedImage overBackground(BufferedImage mask) {
    BufferedImage image =
        new BufferedImage(mask.getWidth(), mask.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      g.setColor(new Color(0x0C0A1B));
      g.fillRect(0, 0, image.getWidth(), image.getHeight());
      g.drawImage(mask, 0, 0, null);
      return image;
    } finally {
      g.dispose();
    }
  }

  public void testGlowMaskRequestsAreDeduplicatedAndClearedWithoutBlockingPaint() {
    EditorEx editor = createColoredEditor("alpha");
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    CountDownLatch started = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ThreadPoolExecutor executor =
        new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(128));
    GlowAtlas atlas = new GlowAtlas(executor);
    try {
      executor.execute(() -> {
        started.countDown();
        try {
          release.await();
        } catch (InterruptedException exception) {
          Thread.currentThread().interrupt();
        }
      });
      assertTrue(started.await(5, TimeUnit.SECONDS));
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      TextRuns.Run run = frame.runs().getFirst();
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6, INK));
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6, INK));
      assertEquals(1, executor.getQueue().size());
      atlas.clear();
      assertEquals(0, executor.getQueue().size());
      assertFalse(atlas.hasPending());
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6, INK));
      Rectangle[] repainted = new Rectangle[1];
      JComponent component =
          new JComponent() {
            @Override
            public void repaint(Rectangle region) {
              repainted[0] = region;
            }
          };
      atlas.repaintWhenReady(component, new Rectangle(0, 0, 20, 20));
      atlas.repaintWhenReady(component, new Rectangle(10, 10, 20, 20));
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(300));
      release.countDown();
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      while (atlas.hasPending() && System.nanoTime() < deadline)
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
      assertFalse(atlas.hasPending());
      assertEquals(0, atlas.size());
      while (repainted[0] == null && System.nanoTime() < deadline) {
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue();
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
      }
      assertEquals(new Rectangle(0, 0, 30, 30), repainted[0]);
      assertNotNull(awaitMask(atlas, frame, run, 0, 6));
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new AssertionError(exception);
    } finally {
      release.countDown();
      atlas.close();
      g.dispose();
    }
  }

  public void testClearedRunningGlowJobCannotPublishStaleMask() throws InterruptedException {
    EditorEx editor = createColoredEditor("alpha");
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    CountDownLatch firstStarted = new CountDownLatch(1);
    CountDownLatch secondStarted = new CountDownLatch(1);
    CountDownLatch firstRelease = new CountDownLatch(1);
    CountDownLatch secondRelease = new CountDownLatch(1);
    AtomicInteger jobs = new AtomicInteger();
    ThreadPoolExecutor executor =
        new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(128)) {
          @Override
          protected void beforeExecute(Thread thread, Runnable task) {
            boolean first = jobs.getAndIncrement() == 0;
            (first ? firstStarted : secondStarted).countDown();
            try {
              (first ? firstRelease : secondRelease).await();
            } catch (InterruptedException exception) {
              Thread.currentThread().interrupt();
            }
          }
        };
    GlowAtlas atlas = new GlowAtlas(executor);
    try {
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      TextRuns.Run run = frame.runs().getFirst();
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6, INK));
      assertTrue(firstStarted.await(5, TimeUnit.SECONDS));
      atlas.clear();
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6, INK));
      firstRelease.countDown();
      assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
      assertEquals(0, atlas.size());
      assertTrue(atlas.hasPending());
      secondRelease.countDown();
      assertNotNull(awaitMask(atlas, frame, run, 0, 6));
    } finally {
      firstRelease.countDown();
      secondRelease.countDown();
      atlas.close();
      g.dispose();
    }
  }

  public void testPendingGlowRepaintCoversResultingHalo() throws InterruptedException {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
      values.glowOpacity = 100;
    });
    EditorEx editor = createColoredEditor("alpha == beta 日本語\n");
    editor.getColorsScheme().setUseLigatures(true);
    for (double scale : new double[] {1, 2}) {
      Rectangle dirty =
          assertPendingGlowRepaintCovers(editor, new Rectangle(0, 0, WIDTH, HEIGHT), scale);
      assertTrue(
          "repaint covers most of the viewport", dirty.width * dirty.height < WIDTH * HEIGHT / 2);
      System.out.printf(
          "[CyberpunkEffects] pending glow repaint @%.0fx: %d pixels%n",
          scale, dirty.width * dirty.height);
    }
  }

  public void testPendingGlowRepaintCoversPartialClipAndInlay() throws InterruptedException {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
      values.glowOpacity = 100;
      values.glowRadius = 24;
    });
    EditorEx editor = createColoredEditor("alpha\tbold 日本語\nsecond line != zeta\n");
    editor.getColorsScheme().setUseLigatures(true);
    editor.setFontSize(21);
    addInlay(editor, 2);
    for (double scale : new double[] {0.5, 1, 1.25, 2}) {
      assertPendingGlowRepaintCovers(editor, new Rectangle(40, 4, 100, 25), scale);
    }
  }

  public void testDensePendingGlowFallsBackToFullClip() throws InterruptedException {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
    });
    EditorEx editor =
        createColoredEditor(
            "alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi"
                + " rho sigma tau upsilon\n");
    Rectangle clip = new Rectangle(0, 0, WIDTH, HEIGHT);
    assertEquals(clip, assertPendingGlowRepaintCovers(editor, clip, 1));
  }

  public void testLongPendingGlowRunFallsBackToFullClip() throws InterruptedException {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
    });
    EditorEx editor = createColoredEditor("a".repeat(300));
    Rectangle clip = new Rectangle(0, 0, WIDTH, HEIGHT);
    assertEquals(clip, assertPendingGlowRepaintCovers(editor, clip, 1));
  }

  public void testPendingGlowRepaintCoversWrappingFoldsAndSelection() throws InterruptedException {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
    });
    String text = "alpha beta gamma delta epsilon zeta eta theta iota kappa\n";
    EditorEx editor = createColoredEditor(text);
    EditorColorsScheme scheme =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    scheme.setColor(EditorColors.SELECTION_FOREGROUND_COLOR, Color.WHITE);
    editor.setColorsScheme(scheme);
    editor.getSelectionModel().setSelection(0, 3);
    editor
        .getFoldingModel()
        .runBatchFoldingOperation(() -> {
          FoldRegion fold =
              editor
                  .getFoldingModel()
                  .addFoldRegion(text.indexOf("beta"), text.indexOf("delta"), "...");
          assertNotNull(fold);
          fold.setExpanded(false);
        });
    EditorTestUtil.configureSoftWrapsAndViewport(editor, 25, 30);
    assertFalse(editor.getSoftWrapModel().getRegisteredSoftWraps().isEmpty());
    for (double scale : new double[] {1.25, 2}) {
      assertPendingGlowRepaintCovers(editor, new Rectangle(0, 0, 180, 60), scale);
    }
  }

  public void testGlowAndGradientTogetherStayWithinGlowPadding() {
    EditorEx editor = createColoredEditor(CODE);
    Color background = editor.getBackgroundColor();
    BufferedImage plain =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage glowOnly =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.gradientEnabled = false;
            });
    BufferedImage both =
        paintWith(
            editor,
            1,
            values -> {
              values.allSchemes = true;
              values.gradientHueShift = 120;
            });
    int padding = GlowAtlas.padding(new EffectsSettings.Values().glowRadius) + 1;
    int backgroundRgb = background.getRGB() | 0xFF000000;
    int gradientInk = 0;
    for (int y = 0; y < plain.getHeight(); y++) {
      for (int x = 0; x < plain.getWidth(); x++) {
        if (plain.getRGB(x, y) == both.getRGB(x, y)) continue;
        assertTrue(
            "effects too far from text at " + x + "," + y,
            hasInkNearby(plain, background, x, y, padding));
        if (plain.getRGB(x, y) != backgroundRgb && both.getRGB(x, y) != glowOnly.getRGB(x, y))
          gradientInk++;
      }
    }
    assertTrue("gradient painted nothing on top of glow", gradientInk > 500);
  }
}
