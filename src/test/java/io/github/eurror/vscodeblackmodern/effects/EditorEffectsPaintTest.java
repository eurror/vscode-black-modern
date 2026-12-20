package io.github.eurror.vscodeblackmodern.effects;

import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.codeInsight.daemon.impl.HighlightInfoType;
import com.intellij.ide.ui.AntialiasingType;
import com.intellij.ide.ui.UISettings;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.EditorCustomElementRenderer;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.Inlay;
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
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JComponent;

public class EditorEffectsPaintTest extends BasePlatformTestCase {
  private static final int WIDTH = 900;
  private static final int HEIGHT = 420;
  private static final Color CYBERPUNK_BACKGROUND = new Color(0x0C0A1B);
  private static final Color[] PALETTE = {
    new Color(0xF1, 0x8B, 0xE9),
    new Color(0x62, 0xDD, 0xEB),
    new Color(0xE6, 0xE6, 0x6A),
    new Color(0x8C, 0xD7, 0xFF),
  };
  private static final String CODE =
      """
      class Neon { fun glow(a: Int) -> Int = a != 0 && a >= 1 || a <= 2 }
      \tval tabbed = "string\tafter tab" // comment www ===
      val long = listOf(alpha, beta, gamma, delta, epsilon, zeta, eta, theta, iota, kappa, lambda, mu, nu, xi, omicron)
      val unicode = "ünïcødé ✓ кириллица 日本語"
      """;

  private EffectsSettings.Values saved;
  private AntialiasingType savedAntialiasing;
  private final List<EditorEx> editors = new ArrayList<>();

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

  public void testAttachesTwoHighlightersToMainEditorsOnlyAndRemovesThemOnDetach() {
    EditorEx main = createEditor(CODE, EditorKind.MAIN_EDITOR);
    EditorEx console = createEditor(CODE, EditorKind.CONSOLE);
    assertEquals(2, effectHighlighters(main).size());
    assertEquals(0, effectHighlighters(console).size());

    WriteCommandAction.runWriteCommandAction(
        getProject(),
        () -> {
          main.getDocument().setText("");
          main.getDocument().setText(CODE + CODE);
        });
    for (RangeHighlighter highlighter : effectHighlighters(main)) {
      assertEquals(0, highlighter.getStartOffset());
      assertEquals(main.getDocument().getTextLength(), highlighter.getEndOffset());
    }

    EditorEffectsService.getInstance().detach(main);
    assertEquals(0, effectHighlighters(main).size());
  }

  public void testOtherSchemesAreUntouchedByDefault() {
    applySettings(values -> values.allSchemes = false);
    EditorEx editor = createColoredEditor(CODE);
    assertFalse(EffectsSettings.CYBERPUNK_SCHEME.equals(editor.getColorsScheme().getName()));
    BufferedImage plain =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage enabled = paintWith(editor, 1, values -> {});
    assertEquals(0, countDifferent(plain, enabled));

    EditorColorsScheme cyberpunk =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    cyberpunk.setName(EffectsSettings.CYBERPUNK_SCHEME);
    editor.setColorsScheme(cyberpunk);
    assertTrue(
        countDifferent(
                paintWith(
                    editor,
                    1,
                    values -> {
                      values.glowEnabled = false;
                      values.gradientEnabled = false;
                    }),
                paintWith(editor, 1, values -> {}))
            > 0);
  }

  public void testChristmasNightEffectsAreEnabledByDefaultWithoutEnablingEveryScheme() {
    EditorEx editor = createColoredEditor(CODE);
    EditorColorsScheme christmas =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    christmas.setName(EffectsSettings.CHRISTMAS_NIGHT_SCHEME);
    editor.setColorsScheme(christmas);
    EffectsSettings settings = EffectsSettings.getInstance();
    assertFalse(settings.snapshot().allSchemes);
    assertTrue(settings.glowActive(editor));
    assertTrue(settings.gradientActive(editor));

    EffectsSettings.Values disabled = settings.snapshot();
    disabled.glowEnabled = false;
    disabled.gradientEnabled = false;
    settings.update(disabled);
    assertFalse(settings.glowActive(editor));
    assertFalse(settings.gradientActive(editor));
  }

  public void testRainyNoirEffectsAreEnabledByDefaultWithoutEnablingEveryScheme() {
    EditorEx editor = createColoredEditor(CODE);
    EditorColorsScheme rainy =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    rainy.setName(EffectsSettings.RAINY_NOIR_SCHEME);
    editor.setColorsScheme(rainy);
    EffectsSettings settings = EffectsSettings.getInstance();
    assertFalse(settings.snapshot().allSchemes);
    assertTrue(settings.glowActive(editor));
    assertTrue(settings.gradientActive(editor));
  }

  public void testRainyNoirGradientsAndGlowAreSelectiveBySyntaxColor() {
    EditorEx editor =
        rainyTokenEditor(
            "keyword"
                + " ".repeat(20)
                + "function"
                + " ".repeat(20)
                + "number"
                + " ".repeat(20)
                + "plain");
    BufferedImage baseline =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage gradient =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = true;
            });
    int[] boundaries = {0, 7, 27, 35, 55, 61, 81, 86};
    for (int i = 0; i < 3; i++) {
      int left =
          editor.logicalPositionToXY(
                  new com.intellij.openapi.editor.LogicalPosition(0, boundaries[2 * i]))
              .x;
      int right =
          editor.logicalPositionToXY(
                  new com.intellij.openapi.editor.LogicalPosition(0, boundaries[2 * i + 1]))
              .x;
      assertTrue(
          "mapped Rainy Noir gradient token " + i + " was not painted",
          countDifferent(baseline, gradient, new Rectangle(left, 0, right - left, HEIGHT)) > 20);
    }
    int plainStart =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 81)).x;
    int plainEnd =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 86)).x;
    assertEquals(
        "plain text received a Rainy Noir gradient",
        0,
        countDifferent(
            baseline, gradient, new Rectangle(plainStart, 0, plainEnd - plainStart, HEIGHT)));

    BufferedImage glow =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = true;
              values.gradientEnabled = false;
            });
    int keywordEnd =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 7)).x;
    int functionStart =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 27)).x;
    int functionEnd =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 35)).x;
    int numberStart =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 55)).x;
    int numberEnd =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 61)).x;
    assertTrue(countDifferent(baseline, glow, new Rectangle(0, 0, keywordEnd, HEIGHT)) > 20);
    assertTrue(
        countDifferent(
                baseline,
                glow,
                new Rectangle(functionStart, 0, functionEnd - functionStart, HEIGHT))
            > 20);
    assertEquals(
        "numbers received Rainy Noir glow",
        0,
        countDifferent(
            baseline, glow, new Rectangle(numberStart, 0, numberEnd - numberStart, HEIGHT)));
  }

  public void testRainyNoirErrorEffectsRequireSemanticErrorRangesNotRedForegrounds() {
    EditorEx ordinary = rainyRedEditor(false);
    EditorEx diagnosed = rainyRedEditor(true);
    assertEquals(Color.BLUE, resolvedRunColorAt(diagnosed, 2, false));
    assertEquals(
        "semantic diagnostic foreground contaminated Rainy Noir token runs",
        Color.RED,
        resolvedRunColorAt(diagnosed, 2, true));
    BufferedImage baseline =
        paintWith(
            ordinary,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage arbitraryRed = paintWith(ordinary, 1, values -> {});
    assertEquals(
        "unrelated red text received Rainy Noir effects",
        0,
        countDifferent(baseline, arbitraryRed));

    BufferedImage diagnosedImage = paintWith(diagnosed, 1, values -> {});
    int split =
        ordinary.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 45)).x;
    int end =
        ordinary.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 54)).x;
    assertTrue(
        "semantic error range received neither the error gradient nor glow",
        countDifferent(arbitraryRed, diagnosedImage, new Rectangle(0, 0, split, HEIGHT)) > 20);
    assertEquals(
        "diagnostic error effects leaked into unrelated red text",
        0,
        countDifferent(arbitraryRed, diagnosedImage, new Rectangle(split, 0, end - split, HEIGHT)));
  }

  public void testRainyNoirWarningsKeepOnlyTheEditorUnderline() {
    EditorEx editor = rainyWarningEditor();
    BufferedImage baseline =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage enabled = paintWith(editor, 1, values -> {});
    assertEquals(
        "warning range received Rainy Noir gradient or glow", 0, countDifferent(baseline, enabled));
  }

  public void testNeonGlowAndGradientRespectSemanticDiagnostics() {
    String text = "keyword" + " ".repeat(20) + "warning" + " ".repeat(20) + "error";
    EditorEx editor = createEditor(text, EditorKind.MAIN_EDITOR);
    EditorColorsScheme neon =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    neon.setName(EffectsSettings.NEON_OVERDRIVE_SCHEME);
    editor.setColorsScheme(neon);
    editor.setBackgroundColor(new Color(0x0D0B1A));
    editor.getSettings().setCaretRowShown(false);
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    addTokenColor(editor, 0, 7, new Color(0xFF2E97));
    addTokenColor(editor, 27, 34, new Color(0xFF2E97));
    addTokenColor(editor, 54, 59, new Color(0xE4E1F5));
    for (HighlightInfoType type : List.of(HighlightInfoType.WARNING, HighlightInfoType.ERROR)) {
      int start = type == HighlightInfoType.WARNING ? 27 : 54;
      int end = type == HighlightInfoType.WARNING ? 34 : 59;
      RangeHighlighter highlighter =
          editor
              .getMarkupModel()
              .addRangeHighlighter(
                  null, start, end, HighlighterLayer.ERROR, HighlighterTargetArea.EXACT_RANGE);
      highlighter.setErrorStripeTooltip(
          HighlightInfo.newHighlightInfo(type).range(start, end).createUnconditionally());
    }

    BufferedImage baseline =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage gradient =
        paintWith(editor, 1, values -> values.glowEnabled = false);
    BufferedImage glow =
        paintWith(editor, 1, values -> values.gradientEnabled = false);
    int warningStart =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 27)).x;
    int warningEnd =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 34)).x;
    int errorStart =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 54)).x;
    int errorEnd =
        editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 59)).x;
    Rectangle warning = new Rectangle(warningStart, 0, warningEnd - warningStart, HEIGHT);
    Rectangle error = new Rectangle(errorStart, 0, errorEnd - errorStart, HEIGHT);
    assertTrue(countDifferent(baseline, gradient, new Rectangle(0, 0, warningStart, HEIGHT)) > 20);
    assertTrue(countDifferent(baseline, glow, new Rectangle(0, 0, warningStart, HEIGHT)) > 20);
    assertEquals(0, countDifferent(baseline, gradient, warning));
    assertEquals(0, countDifferent(baseline, glow, warning));
    assertEquals(0, countDifferent(baseline, gradient, error));
    assertTrue(countDifferent(baseline, glow, error) > 20);
  }

  public void testChristmasNightGradientOnlyRepaintsMappedSyntaxColors() {
    String text = "keyword plain";
    EditorEx editor = createColoredEditor(text);
    EditorColorsScheme christmas =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    christmas.setName(EffectsSettings.CHRISTMAS_NIGHT_SCHEME);
    editor.setColorsScheme(christmas);
    editor.setBackgroundColor(new Color(0x0E1A15));
    addTokenColor(editor, 0, 7, new Color(0xF25563));
    addTokenColor(editor, 8, 13, new Color(0xE8E4D9));

    BufferedImage plain =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage gradient =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = true;
              values.gradientPreset = "Candy Cane";
            });

    int start = editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 0)).x;
    int split = editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 8)).x;
    int end = editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 13)).x;
    assertTrue(
        "mapped keyword received no gradient",
        countDifferent(plain, gradient, new Rectangle(start, 0, split - start, HEIGHT)) > 100);
    assertEquals(
        "plain text was altered by Christmas token gradients",
        0,
        countDifferent(plain, gradient, new Rectangle(split, 0, end - split, HEIGHT)));
  }

  public void testChristmasNightGlowOnlyUsesMappedSyntaxColors() {
    EditorEx editor = createColoredEditor("keyword plain");
    EditorColorsScheme christmas =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    christmas.setName(EffectsSettings.CHRISTMAS_NIGHT_SCHEME);
    editor.setColorsScheme(christmas);
    editor.setBackgroundColor(new Color(0x0E1A15));
    addTokenColor(editor, 0, 7, new Color(0xF25563));
    addTokenColor(editor, 8, 13, new Color(0xE8E4D9));

    BufferedImage plain =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = false;
              values.gradientEnabled = false;
            });
    BufferedImage glow =
        paintWith(
            editor,
            1,
            values -> {
              values.glowEnabled = true;
              values.gradientEnabled = false;
            });

    int split = editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 8)).x;
    int end = editor.logicalPositionToXY(new com.intellij.openapi.editor.LogicalPosition(0, 13)).x;
    assertTrue(
        "mapped keyword received no glow",
        countDifferent(plain, glow, new Rectangle(0, 0, split, HEIGHT)) > 100);
    assertEquals(
        "plain text received Christmas glow",
        0,
        countDifferent(plain, glow, new Rectangle(split, 0, end - split, HEIGHT)));
  }

  public void testGradientRepaintsOnlyExistingInkWithoutLigatures() {
    assertGradientMatchesEditorLayout(false, AntialiasingType.GREYSCALE);
  }

  public void testGradientRepaintsOnlyExistingInkWithLigatures() {
    assertGradientMatchesEditorLayout(true, AntialiasingType.GREYSCALE);
  }

  public void testGradientRepaintsOnlyExistingInkWithSubpixelAntialiasing() {
    assertGradientMatchesEditorLayout(true, AntialiasingType.SUBPIXEL);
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
          GlowAtlas.Mask mask = awaitMask(atlas, frame, run, i, 1, radius);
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

  @SuppressWarnings("serial")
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
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6));
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6));
      assertEquals(1, executor.getQueue().size());
      atlas.clear();
      assertEquals(0, executor.getQueue().size());
      assertFalse(atlas.hasPending());
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6));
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
      assertNotNull(awaitMask(atlas, frame, run, 0, 1, 6));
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
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6));
      assertTrue(firstStarted.await(5, TimeUnit.SECONDS));
      atlas.clear();
      assertSame(GlowAtlas.PENDING, atlas.word(frame.text(), run, 0, 1, 1, 6));
      firstRelease.countDown();
      assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
      assertEquals(0, atlas.size());
      assertTrue(atlas.hasPending());
      secondRelease.countDown();
      assertNotNull(awaitMask(atlas, frame, run, 0, 1, 6));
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

  private static Rectangle assertPendingGlowRepaintCovers(
      EditorEx editor, Rectangle clip, double scale) throws InterruptedException {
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

  public void testSharedFrameIsHandedOverOnceForTheSamePaint() {
    EditorEx editor = createColoredEditor(CODE);
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      FontRenderContext frc = g.getFontRenderContext();
      Rectangle clip = new Rectangle(0, 0, WIDTH, HEIGHT);
      TextRuns.Frame frame = TextRuns.collect(editor, clip, frc);
      SharedFrame shared = new SharedFrame();

      shared.publish(editor, clip, frc, frame);
      assertSame(frame, shared.take(editor, new Rectangle(clip), frc));
      assertNull(shared.take(editor, clip, frc));

      shared.publish(editor, clip, frc, frame);
      assertNull(shared.take(editor, new Rectangle(0, 0, WIDTH, HEIGHT / 2), frc));

      shared.publish(editor, clip, frc, frame);
      WriteCommandAction.runWriteCommandAction(
          getProject(), () -> editor.getDocument().insertString(0, " "));
      assertNull(shared.take(editor, clip, frc));
    } finally {
      g.dispose();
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

  public void testRunsFollowHighlighterColorsAndEditorLayout() {
    EditorEx editor = createColoredEditor(CODE);
    paintWith(editor, 1, values -> values.allSchemes = true);
    BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      assertFalse(frame.runs().isEmpty());
      CharSequence text = editor.getDocument().getImmutableCharSequence();
      for (TextRuns.Run run : frame.runs()) {
        for (int i = run.start(); i < run.end(); i++)
          assertTrue(text.charAt(i) != '\t' && text.charAt(i) != '\n');
        assertTrue(
            "run " + text.subSequence(run.start(), run.end()) + " is not aligned with the editor",
            run.exact());
      }
      int neon = CODE.indexOf("Neon");
      TextRuns.Run neonRun =
          frame.runs().stream()
              .filter(r -> r.start() <= neon && neon < r.end())
              .findFirst()
              .orElseThrow();
      assertTrue(Arrays.asList(PALETTE).contains(neonRun.color()));
    } finally {
      g.dispose();
    }
  }

  public void testScrollingPaintCostIsReported() {
    String[] vocabulary = new String[300];
    Random random = new Random(42);
    for (int i = 0; i < vocabulary.length; i++) {
      StringBuilder word = new StringBuilder();
      for (int length = 2 + random.nextInt(9); word.length() < length; )
        word.append((char) ('a' + random.nextInt(26)));
      vocabulary[i] = word.toString();
    }
    StringBuilder text = new StringBuilder();
    for (int line = 0; line < 2000; line++) {
      text.append("    ".repeat(random.nextInt(3)));
      for (int words = 3 + random.nextInt(8); words > 0; words--) {
        text.append(vocabulary[random.nextInt(vocabulary.length)]);
        text.append(random.nextInt(4) == 0 ? "(" : " ");
      }
      text.append('\n');
    }
    EditorEx editor = createColoredEditor(text.toString());
    int lineHeight = editor.getLineHeight();
    editor.getContentComponent().setSize(WIDTH, 2000 * lineHeight);
    for (double scale : new double[] {1, 2}) {
      long[] plain =
          scrollingPaintNanos(
              editor,
              scale,
              values -> {
                values.allSchemes = true;
                values.glowEnabled = false;
                values.gradientEnabled = false;
              });
      long[] glow =
          scrollingPaintNanos(
              editor,
              scale,
              values -> {
                values.allSchemes = true;
                values.gradientEnabled = false;
              });
      long[] effects = scrollingPaintNanos(editor, scale, values -> values.allSchemes = true);
      System.out.printf(
          "[CyberpunkEffects] scrolling 3 lines/frame @%.0fx p50/p95 us:"
              + " editor %d/%d, glow %d/%d, effects %d/%d%n",
          scale,
          plain[0] / 1000,
          plain[1] / 1000,
          glow[0] / 1000,
          glow[1] / 1000,
          effects[0] / 1000,
          effects[1] / 1000);
    }
  }

  public void testLongLinePaintCostIsReported() {
    EditorEx editor = createColoredEditor("alphaBeta gammaDelta epsilonZeta ".repeat(300));
    editor.getContentComponent().setSize(200_000, HEIGHT);
    applySettings(values -> {
      values.allSchemes = true;
      values.glowEnabled = false;
    });
    BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    Rectangle clip = new Rectangle(0, 0, WIDTH, HEIGHT);
    for (int i = 0; i < 10; i++) paintInto(editor, image, 1, clip);
    long[] samples = new long[40];
    for (int i = 0; i < samples.length; i++) {
      long start = System.nanoTime();
      paintInto(editor, image, 1, clip);
      samples[i] = System.nanoTime() - start;
    }
    Arrays.sort(samples);
    System.out.printf(
        "[CyberpunkEffects] long line gradient p50/p95 us: %d/%d%n",
        samples[20] / 1000, samples[37] / 1000);
  }

  public void testLongTokenGradientPaintCostIsReported() {
    EditorEx editor = createColoredEditor("alphaBeta".repeat(900));
    editor.getContentComponent().setSize(200_000, HEIGHT);
    applySettings(values -> {
      values.allSchemes = true;
      values.glowEnabled = false;
    });
    BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    Rectangle clip = new Rectangle(0, 0, WIDTH, HEIGHT);
    for (int i = 0; i < 20; i++) paintInto(editor, image, 1, clip);
    long[] samples = new long[100];
    for (int i = 0; i < samples.length; i++) {
      long start = System.nanoTime();
      paintInto(editor, image, 1, clip);
      samples[i] = System.nanoTime() - start;
    }
    Arrays.sort(samples);
    System.out.printf(
        "[CyberpunkEffects] long token gradient p50/p95 us: %d/%d%n",
        samples[50] / 1000, samples[94] / 1000);
  }

  public void testLongLineCollectsOnlyVisibleChunks() {
    String text = "alphaBeta gammaDelta epsilonZeta ".repeat(300);
    EditorEx editor = createColoredEditor(text);
    editor.getContentComponent().setSize(200_000, HEIGHT);
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      FontRenderContext frc = g.getFontRenderContext();
      for (int scroll : new int[] {0, 30_000}) {
        Rectangle area = new Rectangle(scroll, 0, WIDTH, HEIGHT);
        TextRuns.Frame frame = TextRuns.collect(editor, area, frc);
        assertFalse(frame.runs().isEmpty());
        int first = frame.runs().stream().mapToInt(TextRuns.Run::start).min().orElseThrow();
        int last = frame.runs().stream().mapToInt(TextRuns.Run::end).max().orElseThrow();
        assertTrue("collected " + (last - first) + " chars", last - first < 2048);
        int visible =
            editor.logicalPositionToOffset(editor.xyToLogicalPosition(area.getLocation()));
        assertTrue(first <= visible && visible < last);
      }
    } finally {
      g.dispose();
    }
  }

  public void testOversizedLineDoesNotSuppressOtherVisibleLines() {
    String text = "first\n" + "x".repeat(TextRuns.MAX_FRAME_CHARS + 1) + "\nlast\n";
    EditorEx editor = createColoredEditor(text);
    List<String> runs = visibleRunTexts(editor);
    assertTrue(runs.toString(), runs.contains("first"));
    assertTrue(runs.toString(), runs.contains("last"));
    assertFalse(runs.toString(), runs.stream().anyMatch(run -> run.length() > 1000));
  }

  public void testLargeCollapsedRegionPreservesVisibleRuns() {
    EditorEx small = editorWithFold(100);
    EditorEx large = editorWithFold(TextRuns.MAX_FRAME_CHARS + 1);
    List<String> expected = visibleRunSummary(small);
    assertTrue(expected.toString(), expected.stream().anyMatch(run -> run.startsWith("prefix:")));
    assertTrue(expected.toString(), expected.stream().anyMatch(run -> run.startsWith("suffix:")));
    assertEquals(expected, visibleRunSummary(large));
    for (double scale : new double[] {1, 2}) {
      applySettings(values -> {
        values.allSchemes = true;
        values.glowEnabled = false;
      });
      BufferedImage smallImage =
          new BufferedImage(
              (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
      BufferedImage largeImage =
          new BufferedImage(
              (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
      paintInto(small, smallImage, scale);
      paintInto(large, largeImage, scale);
      assertEquals(
          "folded rendering differs at scale " + scale, 0, countDifferent(smallImage, largeImage));
      BufferedImage smallEffects = paintWith(small, scale, values -> values.allSchemes = true);
      BufferedImage largeEffects = paintWith(large, scale, values -> values.allSchemes = true);
      assertEquals(
          "folded effects differ at scale " + scale, 0, countDifferent(smallEffects, largeEffects));
    }
  }

  public void testFoldedFrameCollectionCostIsReported() {
    EditorEx[] editors = {editorWithFold(100), editorWithFold(TextRuns.MAX_FRAME_CHARS + 1)};
    long[][] samples = {new long[100], new long[100]};
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      Rectangle area = new Rectangle(0, 0, WIDTH, HEIGHT);
      FontRenderContext frc = g.getFontRenderContext();
      for (int i = 0; i < 120; i++) {
        for (int j = 0; j < editors.length; j++) {
          int index = (i + j) % editors.length;
          long start = System.nanoTime();
          TextRuns.Frame frame = TextRuns.collect(editors[index], area, frc);
          long elapsed = System.nanoTime() - start;
          assertFalse(frame.runs().isEmpty());
          if (i >= 20) samples[index][i - 20] = elapsed;
        }
      }
    } finally {
      g.dispose();
    }
    Arrays.sort(samples[0]);
    Arrays.sort(samples[1]);
    System.out.printf(
        "[CyberpunkEffects] folded frame collect p50/p95 us: short %d/%d, large %d/%d%n",
        samples[0][50] / 1000, samples[0][94] / 1000, samples[1][50] / 1000, samples[1][94] / 1000);
  }

  private EditorEx editorWithFold(int foldedLength) {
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

  private static List<String> visibleRunSummary(EditorEx editor) {
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      return frame.runs().stream()
          .map(run ->
              frame.text().subSequence(run.start(), run.end())
                  + ":"
                  + run.x()
                  + ":"
                  + run.baseline()
                  + ":"
                  + run.color().getRGB()
                  + ":"
                  + run.exact())
          .toList();
    } finally {
      g.dispose();
    }
  }

  private static List<String> visibleRunTexts(EditorEx editor) {
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      return frame.runs().stream()
          .map(run -> frame.text().subSequence(run.start(), run.end()).toString())
          .toList();
    } finally {
      g.dispose();
    }
  }

  public void testGlowCompletionRepaintCostIsReported() throws InterruptedException {
    applySettings(values -> {
      values.allSchemes = true;
      values.gradientEnabled = false;
    });
    EditorEx editor = createColoredEditor("alpha == beta 日本語\n");
    editor.getColorsScheme().setUseLigatures(true);
    for (double scale : new double[] {1, 2}) {
      Rectangle full = new Rectangle(0, 0, WIDTH, HEIGHT);
      Rectangle dirty = assertPendingGlowRepaintCovers(editor, full, scale);
      BufferedImage image =
          paintWith(
              editor,
              scale,
              values -> {
                values.allSchemes = true;
                values.gradientEnabled = false;
              });
      Rectangle[] clips = {full, dirty};
      long[][] samples = {new long[100], new long[100]};
      for (int i = 0; i < 120; i++) {
        for (int j = 0; j < clips.length; j++) {
          int index = (i + j) % clips.length;
          long start = System.nanoTime();
          paintInto(editor, image, scale, clips[index]);
          if (i >= 20) samples[index][i - 20] = System.nanoTime() - start;
        }
      }
      Arrays.sort(samples[0]);
      Arrays.sort(samples[1]);
      System.out.printf(
          "[CyberpunkEffects] glow completion repaint @%.0fx p50/p95 us: full %d/%d, clipped"
              + " %d/%d%n",
          scale,
          samples[0][50] / 1000,
          samples[0][94] / 1000,
          samples[1][50] / 1000,
          samples[1][94] / 1000);
    }
  }

  public void testGradientPartialRepaintMatchesFullRepaintOnLongLine() {
    EditorEx editor = createColoredEditor("alphaBeta gammaDelta epsilonZeta ".repeat(300));
    editor.getContentComponent().setSize(200_000, HEIGHT);
    applySettings(values -> {
      values.allSchemes = true;
      values.glowEnabled = false;
    });
    Rectangle clip = new Rectangle(250, 0, 400, HEIGHT);
    for (double scale : new double[] {1, 2}) {
      BufferedImage full =
          new BufferedImage(
              (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
      BufferedImage partial =
          new BufferedImage(
              (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
      paintInto(editor, full, scale);
      paintInto(editor, partial, scale, clip);
      for (int y = 0; y < full.getHeight(); y++) {
        for (int x = (int) (clip.x * scale) + 2; x < (int) (clip.getMaxX() * scale) - 2; x++) {
          assertEquals(
              "partial repaint at " + x + "," + y, full.getRGB(x, y), partial.getRGB(x, y));
        }
      }
    }
  }

  public void testGradientPartialRepaintMatchesFullRepaintOnLongToken() {
    EditorEx editor = createColoredEditor("alphaBeta".repeat(900));
    editor.getContentComponent().setSize(200_000, HEIGHT);
    editor.getColorsScheme().setUseLigatures(true);
    applySettings(values -> {
      values.allSchemes = true;
      values.glowEnabled = false;
    });
    for (double scale : new double[] {0.5, 1, 1.25, 2}) {
      for (int scroll : new int[] {0, 6000}) {
        BufferedImage full =
            new BufferedImage(
                (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
        paintInto(editor, full, scale, new Rectangle(scroll, 0, WIDTH, HEIGHT), scroll);
        for (int left : new int[] {0, 250, 600}) {
          Rectangle clip = new Rectangle(scroll + left, 0, 180, HEIGHT);
          BufferedImage partial =
              new BufferedImage(
                  (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
          paintInto(editor, partial, scale, clip, scroll);
          for (int y = 0; y < full.getHeight(); y++) {
            for (int x = (int) (left * scale) + 2;
                x < (int) ((left + clip.width) * scale) - 2;
                x++) {
              assertEquals(
                  "partial repaint at " + x + "," + y, full.getRGB(x, y), partial.getRGB(x, y));
            }
          }
        }
      }
    }
  }

  private static long[] scrollingPaintNanos(
      EditorEx editor, double scale, Consumer<EffectsSettings.Values> customizer) {
    applySettings(customizer);
    BufferedImage image =
        new BufferedImage(
            (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
    int lineHeight = editor.getLineHeight();
    int frames = 400;
    long[] samples = new long[frames - 20];
    for (int frame = 0; frame < frames; frame++) {
      int top = frame * 3 * lineHeight;
      Graphics2D g = image.createGraphics();
      try {
        g.scale(scale, scale);
        g.translate(0, -top);
        g.setClip(0, top, WIDTH, HEIGHT);
        long start = System.nanoTime();
        editor.getContentComponent().paint(g);
        long elapsed = System.nanoTime() - start;
        if (frame >= 20) samples[frame - 20] = elapsed;
      } finally {
        g.dispose();
      }
    }
    Arrays.sort(samples);
    return new long[] {
      samples[samples.length / 2], samples[(int) Math.ceil(samples.length * 0.95) - 1]
    };
  }

  public void testCollectCostIsReported() {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 40; i++) text.append(CODE);
    EditorEx editor = createColoredEditor(text.toString());
    paintWith(editor, 1, values -> values.allSchemes = true);
    int padding = GlowAtlas.padding(new EffectsSettings.Values().glowRadius);
    Rectangle area = new Rectangle(-padding, -padding, WIDTH + 2 * padding, HEIGHT + 2 * padding);
    for (double scale : new double[] {1, 2}) {
      BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = image.createGraphics();
      try {
        g.scale(scale, scale);
        FontRenderContext frc = g.getFontRenderContext();
        for (int i = 0; i < 20; i++) TextRuns.collect(editor, area, frc);
        long[] samples = new long[100];
        int glyphs = 0;
        for (int i = 0; i < samples.length; i++) {
          long start = System.nanoTime();
          TextRuns.Frame frame = TextRuns.collect(editor, area, frc);
          samples[i] = System.nanoTime() - start;
          glyphs = frame.runs().stream().mapToInt(run -> run.glyphs().getNumGlyphs()).sum();
        }
        Arrays.sort(samples);
        System.out.printf(
            "[CyberpunkEffects] collect full viewport @%.0fx p50/p95 us: %d/%d, %d runs-glyphs%n",
            scale, samples[50] / 1000, samples[94] / 1000, glyphs);
      } finally {
        g.dispose();
      }
    }
  }

  public void testPaintCostIsReported() {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 40; i++) text.append(CODE);
    EditorEx editor = createColoredEditor(text.toString());
    int padding = GlowAtlas.padding(new EffectsSettings.Values().glowRadius);
    Rectangle viewport = new Rectangle(0, 0, WIDTH, HEIGHT);
    Rectangle line =
        new Rectangle(
            0, 8 * editor.getLineHeight() - padding, WIDTH, editor.getLineHeight() + 2 * padding);
    for (double scale : new double[] {1, 2}) {
      for (Rectangle clip : new Rectangle[] {viewport, line}) {
        long plain =
            medianPaintNanos(
                editor,
                scale,
                clip,
                values -> {
                  values.allSchemes = true;
                  values.glowEnabled = false;
                  values.gradientEnabled = false;
                });
        long glow =
            medianPaintNanos(
                editor,
                scale,
                clip,
                values -> {
                  values.allSchemes = true;
                  values.gradientEnabled = false;
                });
        long gradient =
            medianPaintNanos(
                editor,
                scale,
                clip,
                values -> {
                  values.allSchemes = true;
                  values.glowEnabled = false;
                });
        long effects = medianPaintNanos(editor, scale, clip, values -> values.allSchemes = true);
        System.out.printf(
            "[CyberpunkEffects] %s %dx%d @%.0fx: editor %d us, +glow %d us, +gradient %d us,"
                + " editor+effects %d us%n",
            clip == viewport ? "full viewport" : "one line + glow padding",
            clip.width,
            clip.height,
            scale,
            plain / 1000,
            glow / 1000,
            gradient / 1000,
            effects / 1000);
        assertTrue("effects paint took " + effects / 1_000_000 + " ms", effects < 500_000_000L);
      }
    }
  }

  public void testColdAtlasPaintCostIsReported() {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 40; i++) text.append(CODE);
    EditorEx editor = createColoredEditor(text.toString());
    Rectangle viewport = new Rectangle(0, 0, WIDTH, HEIGHT);
    for (double scale : new double[] {1, 2}) {
      BufferedImage image =
          new BufferedImage(
              (int) (WIDTH * scale), (int) (HEIGHT * scale), BufferedImage.TYPE_INT_RGB);
      long[] samples = new long[20];
      for (int i = 0; i < samples.length; i++) {
        applySettings(values -> {
          values.allSchemes = true;
          values.glowRadius = 5;
        });
        applySettings(values -> values.allSchemes = true);
        long start = System.nanoTime();
        paintInto(editor, image, scale, viewport);
        samples[i] = System.nanoTime() - start;
      }
      Arrays.sort(samples);
      long median = samples[samples.length / 2];
      System.out.printf(
          "[CyberpunkEffects] cold atlas full viewport @%.0fx p50/p95 us: %d/%d%n",
          scale, median / 1000, samples[18] / 1000);
      assertTrue("cold paint took " + median / 1_000_000 + " ms", median < 2_000_000_000L);
    }
  }

  public void testHighlightingLongFileDoesNotFloodEventQueue() {
    applySettings(values -> values.allSchemes = true);
    String line = "val long = listOf(alpha, beta, gamma, delta, epsilon, zeta, eta, theta) // c\n";
    createColoredEditor(line.repeat(20_000));
    long start = System.nanoTime();
    PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue();
    long elapsed = System.nanoTime() - start;
    assertTrue("glow repaints took " + elapsed / 1_000_000 + " ms", elapsed < 500_000_000L);
  }

  private void assertGradientMatchesEditorLayout(boolean ligatures, AntialiasingType antialiasing) {
    UISettings.getInstance().setEditorAAType(antialiasing);
    EditorEx editor = createColoredEditor(CODE);
    editor.getColorsScheme().setUseLigatures(ligatures);
    addInlay(editor, CODE.indexOf("(a: Int)") + 1);
    Color background = editor.getBackgroundColor();
    assertEquals(expectedTextHint(antialiasing), textAntialiasingDuringPaint(editor));
    assertEquals(ligatures, usesLigatureFonts(editor));
    for (double scale : new double[] {1, 2}) {
      for (int fontSize : new int[] {13, 21}) {
        editor.setFontSize(fontSize);
        for (boolean softWraps : new boolean[] {false, true}) {
          if (softWraps) {
            EditorTestUtil.configureSoftWrapsAndViewport(
                editor, 60, HEIGHT / editor.getLineHeight());
          } else {
            editor.getSettings().setUseSoftWraps(false);
          }
          String label =
              "ligatures="
                  + ligatures
                  + " aa="
                  + antialiasing
                  + " scale="
                  + scale
                  + " font="
                  + fontSize
                  + " softWraps="
                  + softWraps;
          BufferedImage plain =
              paintWith(
                  editor,
                  scale,
                  values -> {
                    values.allSchemes = true;
                    values.glowEnabled = false;
                    values.gradientEnabled = false;
                  });
          if (softWraps)
            assertFalse(label, editor.getSoftWrapModel().getRegisteredSoftWraps().isEmpty());
          BufferedImage gradient =
              paintWith(
                  editor,
                  scale,
                  values -> {
                    values.allSchemes = true;
                    values.glowEnabled = false;
                    values.gradientHueShift = 120;
                  });
          int changed = 0;
          int foreign = 0;
          for (int y = 0; y < plain.getHeight(); y++) {
            for (int x = 0; x < plain.getWidth(); x++) {
              if (plain.getRGB(x, y) == gradient.getRGB(x, y)) continue;
              changed++;
              if (plain.getRGB(x, y) == (background.getRGB() | 0xFF000000)) foreign++;
            }
          }
          assertTrue(label + ": gradient changed nothing", changed > 500);
          assertEquals(label + ": gradient painted outside the editor's glyphs", 0, foreign);
        }
      }
    }
  }

  private static boolean usesLigatureFonts(EditorEx editor) {
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      TextRuns.Frame frame =
          TextRuns.collect(editor, new Rectangle(0, 0, WIDTH, HEIGHT), g.getFontRenderContext());
      return frame.runs().stream().anyMatch(run -> run.font().hasLayoutAttributes());
    } finally {
      g.dispose();
    }
  }

  private static Object expectedTextHint(AntialiasingType antialiasing) {
    return antialiasing == AntialiasingType.SUBPIXEL
        ? RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB
        : RenderingHints.VALUE_TEXT_ANTIALIAS_ON;
  }

  private static Object textAntialiasingDuringPaint(EditorEx editor) {
    Object[] hint = new Object[1];
    RangeHighlighter probe =
        editor
            .getMarkupModel()
            .addRangeHighlighter(
                0,
                editor.getDocument().getTextLength(),
                HighlighterLayer.FIRST,
                null,
                HighlighterTargetArea.EXACT_RANGE);
    probe.setCustomRenderer((e, h, g) ->
        hint[0] = ((Graphics2D) g).getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
    try {
      paintInto(editor, new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB), 1);
    } finally {
      editor.getMarkupModel().removeHighlighter(probe);
    }
    return hint[0];
  }

  private EditorEx createEditor(String text, EditorKind kind) {
    EditorFactory factory = EditorFactory.getInstance();
    Document document = factory.createDocument(text);
    EditorEx editor = (EditorEx) factory.createEditor(document, getProject(), kind);
    editors.add(editor);
    return editor;
  }

  private EditorEx createColoredEditor(String text) {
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

  private EditorEx rainyRedEditor(boolean semanticError) {
    String text = "error" + " ".repeat(40) + "unrelated";
    EditorEx editor = createEditor(text, EditorKind.MAIN_EDITOR);
    EditorColorsScheme rainy =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    rainy.setName(EffectsSettings.RAINY_NOIR_SCHEME);
    editor.setColorsScheme(rainy);
    editor.setBackgroundColor(new Color(0x0F1113));
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    addTokenColor(editor, 0, text.length(), Color.RED);
    if (semanticError) {
      TextAttributes attributes = new TextAttributes();
      attributes.setForegroundColor(Color.BLUE);
      RangeHighlighter highlighter =
          editor
              .getMarkupModel()
              .addRangeHighlighter(
                  0, 5, HighlighterLayer.ERROR, attributes, HighlighterTargetArea.EXACT_RANGE);
      highlighter.setErrorStripeMarkColor(Color.RED);
      highlighter.setErrorStripeTooltip(
          HighlightInfo.newHighlightInfo(HighlightInfoType.ERROR)
              .range(0, 5)
              .createUnconditionally());
    }

    return editor;
  }

  private EditorEx rainyTokenEditor(String text) {
    EditorEx editor = createEditor(text, EditorKind.MAIN_EDITOR);
    EditorColorsScheme rainy =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    rainy.setName(EffectsSettings.RAINY_NOIR_SCHEME);
    editor.setColorsScheme(rainy);
    editor.setBackgroundColor(new Color(0x0F1113));
    editor.getSettings().setCaretRowShown(false);
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    addTokenColor(editor, 0, 7, new Color(0xE6E8EA));
    addTokenColor(editor, 27, 35, new Color(0xC9A66B));
    addTokenColor(editor, 55, 61, new Color(0x8FA6BC));
    addTokenColor(editor, 81, 86, new Color(0xC9CDD1));
    return editor;
  }

  private EditorEx rainyWarningEditor() {
    EditorEx editor = createEditor("keyword", EditorKind.MAIN_EDITOR);
    EditorColorsScheme rainy =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    rainy.setName(EffectsSettings.RAINY_NOIR_SCHEME);
    editor.setColorsScheme(rainy);
    editor.setBackgroundColor(new Color(0x0F1113));
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    addTokenColor(editor, 0, 7, new Color(0xE6E8EA));
    RangeHighlighter highlighter =
        editor
            .getMarkupModel()
            .addRangeHighlighter(
                null, 0, 7, HighlighterLayer.ERROR, HighlighterTargetArea.EXACT_RANGE);
    highlighter.setErrorStripeMarkColor(new Color(0xA8946A));
    highlighter.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(HighlightInfoType.WARNING)
            .range(0, 7)
            .createUnconditionally());
    return editor;
  }

  private static Color resolvedRunColorAt(EditorEx editor, int offset, boolean rainyNoir) {
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      TextRuns.Frame frame =
          TextRuns.collect(
              editor,
              new Rectangle(0, 0, WIDTH, HEIGHT),
              graphics.getFontRenderContext(),
              rainyNoir);
      return frame.runs().stream()
          .filter(run -> run.start() <= offset && offset < run.end())
          .map(TextRuns.Run::color)
          .findFirst()
          .orElseThrow();
    } finally {
      graphics.dispose();
    }
  }

  private static void addTokenColor(EditorEx editor, int start, int end, Color color) {
    TextAttributes attributes = new TextAttributes();
    attributes.setForegroundColor(color);
    editor
        .getMarkupModel()
        .addRangeHighlighter(
            start, end, HighlighterLayer.SYNTAX + 2, attributes, HighlighterTargetArea.EXACT_RANGE);
  }

  private static void addInlay(EditorEx editor, int offset) {
    Inlay<?> inlay =
        editor
            .getInlayModel()
            .addInlineElement(offset, (EditorCustomElementRenderer) inlayToMeasure -> 37);
    assertNotNull(inlay);
  }

  private static List<RangeHighlighter> effectHighlighters(EditorEx editor) {
    return Arrays.stream(editor.getMarkupModel().getAllHighlighters())
        .filter(h ->
            h.getCustomRenderer() instanceof GlowRenderer
                || h.getCustomRenderer() instanceof GradientRenderer)
        .toList();
  }

  private static void applySettings(Consumer<EffectsSettings.Values> customizer) {
    EffectsSettings.Values values = new EffectsSettings.Values();
    customizer.accept(values);
    EffectsSettings.getInstance().update(values);
  }

  private static BufferedImage paintWith(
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

  private static GlowAtlas.Mask awaitMask(
      GlowAtlas atlas,
      TextRuns.Frame frame,
      TextRuns.Run run,
      int index,
      double scale,
      int radius) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
    GlowAtlas.Mask mask;
    while ((mask = atlas.word(frame.text(), run, index, index + 1, scale, radius))
        == GlowAtlas.PENDING) {
      assertTrue("glow mask timed out", System.nanoTime() < deadline);
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
    }
    return mask;
  }

  private static void paintInto(EditorEx editor, BufferedImage image, double scale) {
    paintInto(editor, image, scale, new Rectangle(0, 0, WIDTH, HEIGHT));
  }

  private static void paintInto(
      EditorEx editor, BufferedImage image, double scale, Rectangle clip) {
    paintInto(editor, image, scale, clip, 0);
  }

  private static void paintInto(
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

  private static long medianPaintNanos(
      EditorEx editor, double scale, Rectangle clip, Consumer<EffectsSettings.Values> customizer) {
    BufferedImage image = paintWith(editor, scale, customizer);
    for (int i = 0; i < 20; i++) paintInto(editor, image, scale, clip);
    long[] samples = new long[31];
    for (int i = 0; i < samples.length; i++) {
      long start = System.nanoTime();
      paintInto(editor, image, scale, clip);
      samples[i] = System.nanoTime() - start;
    }
    Arrays.sort(samples);
    return samples[samples.length / 2];
  }

  private static int countDifferent(BufferedImage a, BufferedImage b) {
    int count = 0;
    for (int y = 0; y < a.getHeight(); y++) {
      for (int x = 0; x < a.getWidth(); x++) {
        if (a.getRGB(x, y) != b.getRGB(x, y)) count++;
      }
    }
    return count;
  }

  private static int countDifferent(BufferedImage a, BufferedImage b, Rectangle area) {
    int count = 0;
    Rectangle bounds = area.intersection(new Rectangle(0, 0, a.getWidth(), a.getHeight()));
    for (int y = bounds.y; y < bounds.y + bounds.height; y++) {
      for (int x = bounds.x; x < bounds.x + bounds.width; x++) {
        if (a.getRGB(x, y) != b.getRGB(x, y)) count++;
      }
    }
    return count;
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
}
