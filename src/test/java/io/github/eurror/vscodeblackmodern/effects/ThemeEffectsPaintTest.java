package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.codeInsight.daemon.impl.HighlightInfoType;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

public class ThemeEffectsPaintTest extends EditorPaintTestCase {

  private static Color resolvedRunColor(EditorEx editor, boolean useDiagnostics) {
    int offset = 2;
    return visibleFrame(editor, useDiagnostics).runs().stream()
        .filter(run -> run.start() <= offset && offset < run.end())
        .map(TextRuns.Run::color)
        .findFirst()
        .orElseThrow();
  }

  private static void addTokenColor(EditorEx editor, int start, int end, Color color) {
    TextAttributes attributes = new TextAttributes();
    attributes.setForegroundColor(color);
    editor
        .getMarkupModel()
        .addRangeHighlighter(
            start, end, HighlighterLayer.SYNTAX + 2, attributes, HighlighterTargetArea.EXACT_RANGE);
  }

  private static void useScheme(EditorEx editor, String name) {
    EditorColorsScheme scheme =
        (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
    scheme.setName(name);
    editor.setColorsScheme(scheme);
  }

  private static BufferedImage paintWithoutEffects(EditorEx editor) {
    return paintWith(
        editor,
        1,
        values -> {
          values.glowEnabled = false;
          values.gradientEnabled = false;
        });
  }

  public void testOtherSchemesAreUntouchedByDefault() {
    applySettings(values -> values.allSchemes = false);
    EditorEx editor = createColoredEditor(CODE);
    org.junit.Assert.assertNotEquals(
        EffectsSettings.CYBERPUNK_SCHEME, editor.getColorsScheme().getName());
    BufferedImage plain = paintWithoutEffects(editor);
    BufferedImage enabled = paintWith(editor, 1, _ -> {});
    assertEquals(0, countDifferent(plain, enabled));

    useScheme(editor, EffectsSettings.CYBERPUNK_SCHEME);
    assertTrue(countDifferent(paintWithoutEffects(editor), paintWith(editor, 1, _ -> {})) > 0);
  }

  public void testChristmasNightEffectsAreEnabledByDefaultWithoutEnablingEveryScheme() {
    EditorEx editor = createColoredEditor(CODE);
    useScheme(editor, EffectsSettings.CHRISTMAS_NIGHT_SCHEME);
    EffectsSettings settings = EffectsSettings.getInstance();
    assertFalse(settings.snapshot().allSchemes);
    assertTrue(RenderProfile.forEditor(editor, settings).glowActive());
    assertTrue(RenderProfile.forEditor(editor, settings).gradientActive());

    EffectsSettings.Values disabled = settings.snapshot();
    disabled.glowEnabled = false;
    disabled.gradientEnabled = false;
    settings.update(disabled);
    assertFalse(RenderProfile.forEditor(editor, settings).glowActive());
    assertFalse(RenderProfile.forEditor(editor, settings).gradientActive());
  }

  public void testRainyNoirEffectsAreEnabledByDefaultWithoutEnablingEveryScheme() {
    EditorEx editor = createColoredEditor(CODE);
    useScheme(editor, EffectsSettings.RAINY_NOIR_SCHEME);
    EffectsSettings settings = EffectsSettings.getInstance();
    assertFalse(settings.snapshot().allSchemes);
    assertTrue(RenderProfile.forEditor(editor, settings).glowActive());
    assertTrue(RenderProfile.forEditor(editor, settings).gradientActive());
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
    BufferedImage baseline = paintWithoutEffects(editor);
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
    assertEquals(Color.BLUE, resolvedRunColor(diagnosed, false));
    assertEquals(
        "semantic diagnostic foreground contaminated Rainy Noir token runs",
        Color.RED,
        resolvedRunColor(diagnosed, true));
    BufferedImage baseline = paintWithoutEffects(ordinary);
    BufferedImage arbitraryRed = paintWith(ordinary, 1, _ -> {});
    assertEquals(
        "unrelated red text received Rainy Noir effects",
        0,
        countDifferent(baseline, arbitraryRed));

    BufferedImage diagnosedImage = paintWith(diagnosed, 1, _ -> {});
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
    BufferedImage baseline = paintWithoutEffects(editor);
    BufferedImage enabled = paintWith(editor, 1, _ -> {});
    assertEquals(
        "warning range received Rainy Noir gradient or glow", 0, countDifferent(baseline, enabled));
  }

  public void testNeonGlowAndGradientRespectSemanticDiagnostics() {
    String text = "keyword" + " ".repeat(20) + "warning" + " ".repeat(20) + "error";
    EditorEx editor = createEditor(text, EditorKind.MAIN_EDITOR);
    useScheme(editor, EffectsSettings.NEON_OVERDRIVE_SCHEME);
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

    BufferedImage baseline = paintWithoutEffects(editor);
    BufferedImage gradient = paintWith(editor, 1, values -> values.glowEnabled = false);
    BufferedImage glow = paintWith(editor, 1, values -> values.gradientEnabled = false);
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

  private EditorEx christmasEditor() {
    EditorEx editor = createColoredEditor("keyword plain");
    useScheme(editor, EffectsSettings.CHRISTMAS_NIGHT_SCHEME);
    editor.setBackgroundColor(new Color(0x0E1A15));
    addTokenColor(editor, 0, 7, new Color(0xF25563));
    addTokenColor(editor, 8, 13, new Color(0xE8E4D9));
    return editor;
  }

  public void testChristmasNightGradientOnlyRepaintsMappedSyntaxColors() {
    EditorEx editor = christmasEditor();
    BufferedImage plain = paintWithoutEffects(editor);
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
    EditorEx editor = christmasEditor();

    BufferedImage plain = paintWithoutEffects(editor);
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

  private EditorEx rainyEditor(String text) {
    EditorEx editor = createEditor(text, EditorKind.MAIN_EDITOR);
    useScheme(editor, EffectsSettings.RAINY_NOIR_SCHEME);
    editor.setBackgroundColor(new Color(0x0F1113));
    editor.getComponent().setSize(WIDTH, HEIGHT);
    editor.getContentComponent().setSize(WIDTH, HEIGHT);
    return editor;
  }

  private EditorEx rainyRedEditor(boolean semanticError) {
    String text = "error" + " ".repeat(40) + "unrelated";
    EditorEx editor = rainyEditor(text);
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
    EditorEx editor = rainyEditor(text);
    editor.getSettings().setCaretRowShown(false);
    addTokenColor(editor, 0, 7, new Color(0xE6E8EA));
    addTokenColor(editor, 27, 35, new Color(0xC9A66B));
    addTokenColor(editor, 55, 61, new Color(0x8FA6BC));
    addTokenColor(editor, 81, 86, new Color(0xC9CDD1));
    return editor;
  }

  private EditorEx rainyWarningEditor() {
    EditorEx editor = rainyEditor("keyword");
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
}
