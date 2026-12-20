package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.codeInsight.daemon.impl.HighlightInfoType;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.util.TextRange;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import java.awt.Color;
import java.util.List;

public class RainyDiagnosticRangesTest extends BasePlatformTestCase {
  private EditorEx editor;

  @Override
  protected void setUp() throws Exception {
    super.setUp();
    editor =
        (EditorEx)
            EditorFactory.getInstance()
                .createEditor(
                    EditorFactory.getInstance().createDocument("red error warning"),
                    getProject(),
                    EditorKind.MAIN_EDITOR);
  }

  @Override
  protected void tearDown() throws Exception {
    EditorFactory.getInstance().releaseEditor(editor);
    super.tearDown();
  }

  public void testOnlySemanticErrorInfoMarksItsExactClippedRange() {
    RangeHighlighter error = highlighter(4, 9);
    error.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(HighlightInfoType.ERROR)
            .range(4, 9)
            .createUnconditionally());
    RangeHighlighter warning = highlighter(10, 17);
    warning.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(HighlightInfoType.WARNING)
            .range(10, 17)
            .createUnconditionally());
    RangeHighlighter weakWarning = highlighter(12, 15);
    weakWarning.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(HighlightInfoType.WEAK_WARNING)
            .range(12, 15)
            .createUnconditionally());
    RangeHighlighter overlappingError = highlighter(6, 11);
    overlappingError.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(HighlightInfoType.ERROR)
            .range(6, 11)
            .createUnconditionally());
    RangeHighlighter ordinaryRed = highlighter(0, 3);
    ordinaryRed.setErrorStripeMarkColor(Color.RED);

    List<TextRange> ranges = RainyDiagnosticRanges.errors(editor, 2, 7);
    assertEquals(List.of(new TextRange(4, 7)), ranges);
    assertEquals(List.of(new TextRange(4, 11)), RainyDiagnosticRanges.errors(editor, 0, 12));
    assertEquals(List.of(new TextRange(10, 12)), RainyDiagnosticRanges.warnings(editor, 8, 12));
    assertEquals(List.of(new TextRange(10, 17)), RainyDiagnosticRanges.warnings(editor, 8, 17));
    assertTrue(RainyDiagnosticRanges.isError(error));
    assertTrue(RainyDiagnosticRanges.hasSemanticInfo(error));
    assertFalse(RainyDiagnosticRanges.isError(warning));
    assertTrue(RainyDiagnosticRanges.isWarning(warning));
    assertTrue(RainyDiagnosticRanges.isWarning(weakWarning));
    assertTrue(RainyDiagnosticRanges.hasSemanticInfo(warning));
    assertFalse(RainyDiagnosticRanges.isError(ordinaryRed));
    assertFalse(RainyDiagnosticRanges.isWarning(ordinaryRed));
    assertFalse(RainyDiagnosticRanges.hasSemanticInfo(ordinaryRed));
    assertFalse(
        RainyDiagnosticRanges.isError(
            highlighterWithSeverity(0, 3, new HighlightSeverity("CUSTOM", 100))));
  }

  public void testMissingSemanticInfoAndNullHighlightersAreNotErrors() {
    assertFalse(RainyDiagnosticRanges.isError(null));
    assertFalse(RainyDiagnosticRanges.isWarning(null));
    assertFalse(RainyDiagnosticRanges.hasSemanticInfo(null));
    assertEquals(List.of(), RainyDiagnosticRanges.errors(editor, 0, 17));
    assertEquals(List.of(), RainyDiagnosticRanges.warnings(editor, 0, 17));
    assertEquals(List.of(), RainyDiagnosticRanges.errors(editor, -1, 17));
    assertEquals(List.of(), RainyDiagnosticRanges.errors(editor, 4, 4));
  }

  private RangeHighlighter highlighter(int start, int end) {
    RangeHighlighter highlighter =
        editor
            .getMarkupModel()
            .addRangeHighlighter(
                null, start, end, HighlighterLayer.ERROR, HighlighterTargetArea.EXACT_RANGE);
    highlighter.setErrorStripeMarkColor(Color.RED);
    return highlighter;
  }

  private RangeHighlighter highlighterWithSeverity(int start, int end, HighlightSeverity severity) {
    RangeHighlighter highlighter = highlighter(start, end);
    highlighter.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(HighlightInfoType.ERROR)
            .severity(severity)
            .range(start, end)
            .createUnconditionally());
    return highlighter;
  }
}
