package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.testFramework.PlatformTestUtil;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Random;
import java.util.function.Consumer;

public class EditorPaintPerformanceTest extends EditorPaintTestCase {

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

  public void testNeonScrollingCostIsReported() {
    StringBuilder text = new StringBuilder();
    for (int line = 0; line < 2000; line++) {
      text.append("public class Item").append(line % 320).append(" implements Listener\n");
    }
    EditorEx editor = createEditor(text.toString(), EditorKind.MAIN_EDITOR);
    EditorColorsScheme scheme =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    scheme.setName(EffectsSettings.NEON_OVERDRIVE_SCHEME);
    editor.setColorsScheme(scheme);
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getComponent().doLayout();
    editor.getContentComponent().setSize(WIDTH, 2000 * editor.getLineHeight());
    TextAttributes attributes = new TextAttributes();
    attributes.setForegroundColor(new Color(0xFF2E97));
    editor
        .getMarkupModel()
        .addRangeHighlighter(
            0,
            text.length(),
            HighlighterLayer.SYNTAX + 1,
            attributes,
            HighlighterTargetArea.EXACT_RANGE);
    for (double scale : new double[] {1, 2}) {
      long[] effects = scrollingPaintNanos(editor, scale, _ -> {});
      System.out.printf(
          "[CyberpunkEffects] neon scrolling @%.0fx p50/p95 us: %d/%d%n",
          scale, effects[0] / 1000, effects[1] / 1000);
    }
  }

  public void testEditAndSelectionCostIsReported() {
    EditorEx editor = createColoredEditor("val alpha = computeValue(beta, gamma)\n".repeat(20_000));
    int offset = editor.getDocument().getLineStartOffset(8) + 6;
    int lineHeight = editor.getLineHeight();
    Rectangle clip = new Rectangle(0, 7 * lineHeight, WIDTH, 3 * lineHeight);
    for (double scale : new double[] {1, 2}) {
      BufferedImage image = paintWith(editor, scale, values -> values.allSchemes = true);
      long[] samples = new long[200];
      WriteCommandAction.runWriteCommandAction(
          getProject(),
          () -> {
            for (int i = -30; i < samples.length; i++) {
              long start = System.nanoTime();
              editor.getDocument().replaceString(offset, offset + 1, (i & 1) == 0 ? "x" : "p");
              editor.getSelectionModel().setSelection(offset, offset + (i & 3));
              paintInto(editor, image, scale, clip);
              if (i >= 0) samples[i] = System.nanoTime() - start;
            }
          });
      Arrays.sort(samples);
      System.out.printf(
          "[CyberpunkEffects] edit+selection 20k @%.0fx p50/p95 us: %d/%d%n",
          scale, samples[100] / 1000, samples[189] / 1000);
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
      text.repeat("    ", random.nextInt(3));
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

  public void testFoldedFrameCollectionCostIsReported() {
    int[] lengths = {100, 4096, 32_000, 65_000, VisibleText.MAX_FRAME_CHARS + 1};
    EditorEx[] editors =
        Arrays.stream(lengths).mapToObj(this::editorWithFold).toArray(EditorEx[]::new);
    long[][] samples = new long[editors.length][200];
    BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      Rectangle area = new Rectangle(0, 0, WIDTH, HEIGHT);
      FontRenderContext frc = g.getFontRenderContext();
      for (int i = 0; i < 260; i++) {
        for (int j = 0; j < editors.length; j++) {
          int index = (i + j) % editors.length;
          long start = System.nanoTime();
          TextRuns.Frame frame = TextRuns.collect(editors[index], area, frc);
          long elapsed = System.nanoTime() - start;
          assertFalse(frame.runs().isEmpty());
          if (i >= 60) samples[index][i - 60] = elapsed;
        }
      }
    } finally {
      g.dispose();
    }
    for (int i = 0; i < lengths.length; i++) {
      Arrays.sort(samples[i]);
      System.out.printf(
          "[CyberpunkEffects] fold %d collect p50/p95 us: %d/%d%n",
          lengths[i], samples[i][100] / 1000, samples[i][189] / 1000);
    }
  }

  public void testPartialLineAtDoubleScaleCostIsReported() {
    EditorEx editor = createColoredEditor(CODE.repeat(40));
    BufferedImage image = paintWith(editor, 2, values -> values.allSchemes = true);
    int padding = GlowAtlas.padding(new EffectsSettings.Values().glowRadius);
    int height = editor.getLineHeight();
    Rectangle[] clips =
        Arrays.stream(new int[] {WIDTH, WIDTH / 2, WIDTH / 5})
            .mapToObj(width -> new Rectangle(0, 8 * height - padding, width, height + 2 * padding))
            .toArray(Rectangle[]::new);
    long[][] samples = new long[clips.length][200];
    for (int i = 0; i < 260; i++) {
      for (int j = 0; j < clips.length; j++) {
        int index = (i + j) % clips.length;
        long start = System.nanoTime();
        paintInto(editor, image, 2, clips[index]);
        long elapsed = System.nanoTime() - start;
        if (i >= 60) samples[index][i - 60] = elapsed;
      }
    }
    for (int i = 0; i < clips.length; i++) {
      Arrays.sort(samples[i]);
      System.out.printf(
          "[CyberpunkEffects] partial %d @2x p50/p95 us: %d/%d%n",
          clips[i].width, samples[i][100] / 1000, samples[i][189] / 1000);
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

  public void testCollectCostIsReported() {
    EditorEx editor = createColoredEditor(CODE.repeat(40));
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
    EditorEx editor = createColoredEditor(CODE.repeat(40));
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
    EditorEx editor = createColoredEditor(CODE.repeat(40));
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
}
