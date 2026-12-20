package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.ui.AntialiasingType;
import com.intellij.ide.ui.UISettings;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.util.TextRange;
import com.intellij.testFramework.EditorTestUtil;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;

public class EditorEffectsPaintTest extends EditorPaintTestCase {

  private static List<String> visibleRunSummary(EditorEx editor) {
    TextRuns.Frame frame = visibleFrame(editor, false);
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
  }

  private static List<String> visibleRunTexts(EditorEx editor) {
    TextRuns.Frame frame = visibleFrame(editor, false);
    return frame.runs().stream()
        .map(run -> frame.text().subSequence(run.start(), run.end()).toString())
        .toList();
  }

  private static boolean usesLigatureFonts(EditorEx editor) {
    return visibleFrame(editor, false).runs().stream()
        .anyMatch(run -> run.font().hasLayoutAttributes());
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
    probe.setCustomRenderer((_, _, g) ->
        hint[0] = ((Graphics2D) g).getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
    try {
      paintInto(editor, new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB), 1);
    } finally {
      editor.getMarkupModel().removeHighlighter(probe);
    }
    return hint[0];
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

  public void testGradientRepaintsOnlyExistingInkWithoutLigatures() {
    assertGradientMatchesEditorLayout(false, AntialiasingType.GREYSCALE);
  }

  public void testGradientRepaintsOnlyExistingInkWithLigatures() {
    assertGradientMatchesEditorLayout(true, AntialiasingType.GREYSCALE);
  }

  public void testGradientRepaintsOnlyExistingInkWithSubpixelAntialiasing() {
    assertGradientMatchesEditorLayout(true, AntialiasingType.SUBPIXEL);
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
    String text = "first\n" + "x".repeat(VisibleText.MAX_FRAME_CHARS + 1) + "\nlast\n";
    EditorEx editor = createColoredEditor(text);
    List<String> runs = visibleRunTexts(editor);
    assertTrue(runs.toString(), runs.contains("first"));
    assertTrue(runs.toString(), runs.contains("last"));
    assertFalse(runs.toString(), runs.stream().anyMatch(run -> run.length() > 1000));
  }

  public void testCollapsedTextBelowFrameLimitDoesNotReachAttributeCollection() {
    EditorEx editor = editorWithFold(65_000);
    var document = editor.getDocument();
    VisibleText visible =
        VisibleText.collect(
            editor, document.getImmutableCharSequence(), new Rectangle(0, 0, WIDTH, HEIGHT));
    assertEquals(
        document.getTextLength() - 65_000,
        visible.spans().stream().mapToInt(TextRange::getLength).sum());
    assertEquals(visibleRunSummary(editorWithFold(100)), visibleRunSummary(editor));
    editor
        .getFoldingModel()
        .runBatchFoldingOperation(
            () -> editor.getFoldingModel().getAllFoldRegions()[0].setExpanded(true));
    assertTrue(visibleRunTexts(editor).stream().anyMatch(s -> s.startsWith("xxx")));
  }

  public void testLargeCollapsedRegionPreservesVisibleRuns() {
    EditorEx small = editorWithFold(100);
    EditorEx large = editorWithFold(VisibleText.MAX_FRAME_CHARS + 1);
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

  public void testClippedLongWordKeepsTheFullGradientAtBothEdges() {
    EditorEx editor = createColoredEditor("fjW".repeat(157));
    editor.getContentComponent().setSize(10_000, HEIGHT);
    editor.getColorsScheme().setUseLigatures(false);
    applySettings(values -> {
      values.allSchemes = true;
      values.glowEnabled = false;
    });
    for (double scale : new double[] {1, 1.25, 2}) {
      int width = (int) (6000 * scale);
      int height = (int) (editor.getLineHeight() * scale);
      BufferedImage full = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      BufferedImage partial = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      paintInto(editor, full, scale, new Rectangle(0, 0, 6000, editor.getLineHeight()));
      for (int x : new int[] {0, 448, 1952, 3488}) {
        Rectangle clip = new Rectangle(x, 0, 160, editor.getLineHeight());
        paintInto(editor, partial, scale, clip);
        assertEquals(
            0,
            countDifferent(
                full, partial, new Rectangle((int) (x * scale), 0, (int) (160 * scale), height)));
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
}
