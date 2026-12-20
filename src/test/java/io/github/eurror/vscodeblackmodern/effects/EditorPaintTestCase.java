package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.ui.AntialiasingType;
import com.intellij.ide.ui.UISettings;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.Inlay;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class EditorPaintTestCase extends BasePlatformTestCase {
  static final int WIDTH = 900;
  static final int HEIGHT = 420;
  static final Color[] PALETTE = {
    new Color(0xF1, 0x8B, 0xE9),
    new Color(0x62, 0xDD, 0xEB),
    new Color(0xE6, 0xE6, 0x6A),
    new Color(0x8C, 0xD7, 0xFF),
  };
  static final String CODE =
      """
      class Neon { fun glow(a: Int) -> Int = a != 0 && a >= 1 || a <= 2 }
      \tval tabbed = "string\tafter tab" // comment www ===
      val long = listOf(alpha, beta, gamma, delta, epsilon, zeta, eta, theta, iota, kappa, lambda, mu, nu, xi, omicron)
      val unicode = "ünïcødé ✓ кириллица 日本語"
      """;
  private static final Color CYBERPUNK_BACKGROUND = new Color(0x0C0A1B);
  private final List<EditorEx> editors = new ArrayList<>();
  private EffectsSettings.Values saved;
  private AntialiasingType savedAntialiasing;

  static Rectangle assertPendingGlowRepaintCovers(EditorEx editor, Rectangle clip, double scale)
      throws InterruptedException {
    RangeHighlighter highlighter = effectHighlighters(editor).getFirst();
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
      GlowRenderer renderer =
          new GlowRenderer(EffectsSettings.getInstance(), atlas, new SharedFrame());
      BufferedImage image =
          new BufferedImage(
              (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = image.createGraphics();
      try {
        g.scale(scale, scale);
        g.setClip(clip);
        renderer.paint(editor, highlighter, g);
        Rectangle dirty = atlas.pendingRepaint(editor.getContentComponent());
        assertNotNull(dirty);
        release.countDown();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (atlas.hasPending() && System.nanoTime() < deadline)
          LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
        assertFalse("glow rendering timed out", atlas.hasPending());
        renderer.paint(editor, highlighter, g);
        int pixels = 0;
        for (int y = 0; y < image.getHeight(); y++) {
          for (int x = 0; x < image.getWidth(); x++) {
            if ((image.getRGB(x, y) >>> 24) == 0) continue;
            pixels++;
            assertTrue("missing repaint at " + x + "," + y, dirty.contains(x / scale, y / scale));
          }
        }
        assertTrue("no glow pixels", pixels > 0);
        return dirty;
      } finally {
        g.dispose();
      }
    } finally {
      release.countDown();
      atlas.close();
    }
  }

  static TextRuns.Frame visibleFrame(EditorEx editor, boolean useDiagnostics) {
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      return TextRuns.collect(
          editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext(), useDiagnostics);
    } finally {
      g.dispose();
    }
  }

  static void addInlay(EditorEx editor, int offset) {
    Inlay<?> inlay = editor.getInlayModel().addInlineElement(offset, _ -> 37);
    assertNotNull(inlay);
  }

  static List<RangeHighlighter> effectHighlighters(EditorEx editor) {
    return Arrays.stream(editor.getMarkupModel().getAllHighlighters())
        .filter(h ->
            h.getCustomRenderer() instanceof GlowRenderer
                || h.getCustomRenderer() instanceof GradientRenderer)
        .toList();
  }

  static void applySettings(Consumer<EffectsSettings.Values> customizer) {
    EffectsSettings.Values values = new EffectsSettings.Values();
    customizer.accept(values);
    EffectsSettings.getInstance().update(values);
  }

  static BufferedImage paintWith(
      EditorEx editor, double scale, Consumer<EffectsSettings.Values> customizer) {
    applySettings(customizer);
    BufferedImage image =
        new BufferedImage(
            (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
    paintInto(editor, image, scale);
    GlowAtlas atlas = EditorEffectsService.getInstance().atlas();
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
    while (atlas.hasPending()) {
      assertTrue("glow rendering timed out", System.nanoTime() < deadline);
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
    }
    paintInto(editor, image, scale);
    while (atlas.hasPending()) {
      assertTrue("glow rendering timed out", System.nanoTime() < deadline);
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
      if (!atlas.hasPending()) paintInto(editor, image, scale);
    }
    return image;
  }

  static void paintInto(EditorEx editor, BufferedImage image, double scale) {
    paintInto(editor, image, scale, new Rectangle(0, 0, WIDTH, HEIGHT));
  }

  static void paintInto(EditorEx editor, BufferedImage image, double scale, Rectangle clip) {
    paintInto(editor, image, scale, clip, 0);
  }

  static void paintInto(
      EditorEx editor, BufferedImage image, double scale, Rectangle clip, int scrollX) {
    Graphics2D g = image.createGraphics();
    try {
      g.scale(scale, scale);
      g.translate(-scrollX, 0);
      g.setClip(clip);
      editor.getContentComponent().paint(g);
    } finally {
      g.dispose();
    }
  }

  static int countDifferent(BufferedImage a, BufferedImage b) {
    return countDifferent(a, b, new Rectangle(a.getWidth(), a.getHeight()));
  }

  static int countDifferent(BufferedImage a, BufferedImage b, Rectangle area) {
    int count = 0;
    Rectangle bounds = area.intersection(new Rectangle(0, 0, a.getWidth(), a.getHeight()));
    for (int y = bounds.y; y < bounds.y + bounds.height; y++) {
      for (int x = bounds.x; x < bounds.x + bounds.width; x++) {
        if (a.getRGB(x, y) != b.getRGB(x, y)) count++;
      }
    }
    return count;
  }

  @Override
  protected void setUp() throws Exception {
    super.setUp();
    saved = EffectsSettings.getInstance().snapshot();
    savedAntialiasing = UISettings.getInstance().getEditorAAType();
  }

  @Override
  protected void tearDown() throws Exception {
    try {
      for (EditorEx editor : editors) EditorFactory.getInstance().releaseEditor(editor);
      editors.clear();
      EffectsSettings.getInstance().update(saved);
      UISettings.getInstance().setEditorAAType(savedAntialiasing);
    } finally {
      super.tearDown();
    }
  }

  EditorEx editorWithFold(int foldedLength) {
    String text = "first\nprefix " + "x".repeat(foldedLength) + " suffix\nlast\n";
    EditorEx editor = createColoredEditor(text);
    int start = "first\nprefix ".length();
    editor
        .getFoldingModel()
        .runBatchFoldingOperation(() -> {
          FoldRegion fold =
              editor.getFoldingModel().addFoldRegion(start, start + foldedLength, "...");
          assertNotNull(fold);
          fold.setExpanded(false);
        });
    return editor;
  }

  EditorEx createEditor(String text, EditorKind kind) {
    EditorFactory factory = EditorFactory.getInstance();
    Document document = factory.createDocument(text);
    EditorEx editor = (EditorEx) factory.createEditor(document, getProject(), kind);
    editors.add(editor);
    return editor;
  }

  EditorEx createColoredEditor(String text) {
    EditorEx editor = createEditor(text, EditorKind.MAIN_EDITOR);
    editor.getSettings().setCaretRowShown(false);
    editor.getSettings().setRightMarginShown(false);
    editor.getSettings().setIndentGuidesShown(false);
    editor.getSettings().setWhitespacesShown(false);
    editor.setCaretEnabled(false);
    editor.setBackgroundColor(CYBERPUNK_BACKGROUND);
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getComponent().doLayout();
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    Matcher matcher = Pattern.compile("[\\p{L}\\d_]+|[^\\s\\p{L}\\d_]+").matcher(text);
    int index = 0;
    while (matcher.find()) {
      TextAttributes attributes = new TextAttributes();
      attributes.setForegroundColor(PALETTE[index % PALETTE.length]);
      if (index % 7 == 3) attributes.setFontType(Font.BOLD);
      editor
          .getMarkupModel()
          .addRangeHighlighter(
              matcher.start(),
              matcher.end(),
              HighlighterLayer.SYNTAX + 1,
              attributes,
              HighlighterTargetArea.EXACT_RANGE);
      index++;
    }

    return editor;
  }
}
