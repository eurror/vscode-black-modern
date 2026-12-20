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

public class DiagnosticRangesTest extends BasePlatformTestCase {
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
    RangeHighlighter error = diagnostic(4, 9, HighlightInfoType.ERROR);
    RangeHighlighter warning = diagnostic(10, 17, HighlightInfoType.WARNING);
    diagnostic(12, 15, HighlightInfoType.WEAK_WARNING);
    diagnostic(6, 11, HighlightInfoType.ERROR);
    RangeHighlighter ordinaryRed = highlighter(0, 3);
    highlighter(0, 3)
        .setErrorStripeTooltip(
            HighlightInfo.newHighlightInfo(HighlightInfoType.ERROR)
                .severity(new HighlightSeverity("CUSTOM", 100))
                .range(0, 3)
                .createUnconditionally());

    DiagnosticRanges ranges = DiagnosticRanges.collect(editor, List.of(new TextRange(0, 12)));
    assertEquals(List.of(new TextRange(4, 11)), ranges.errors());
    assertEquals(List.of(new TextRange(10, 12)), ranges.warnings());
    DiagnosticRanges sparse =
        DiagnosticRanges.collect(editor, List.of(new TextRange(2, 7), new TextRange(8, 17)));
    assertEquals(List.of(new TextRange(4, 7), new TextRange(8, 11)), sparse.errors());
    assertEquals(List.of(new TextRange(10, 17)), sparse.warnings());
    assertFalse(sparse.isError(7));
    assertTrue(sparse.isError(10));
    assertTrue(sparse.isWarning(10));
    assertTrue(DiagnosticRanges.hasSemanticInfo(error));
    assertTrue(DiagnosticRanges.hasSemanticInfo(warning));
    assertFalse(DiagnosticRanges.hasSemanticInfo(ordinaryRed));
  }

  public void testMissingSemanticInfoAndNullHighlightersAreNotErrors() {
    assertFalse(DiagnosticRanges.hasSemanticInfo(null));
    assertEquals(
        DiagnosticRanges.EMPTY, DiagnosticRanges.collect(editor, List.of(new TextRange(0, 17))));
    assertEquals(DiagnosticRanges.EMPTY, DiagnosticRanges.collect(editor, List.of()));
    assertEquals(
        DiagnosticRanges.EMPTY, DiagnosticRanges.collect(editor, List.of(new TextRange(4, 4))));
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

  private RangeHighlighter diagnostic(int start, int end, HighlightInfoType type) {
    RangeHighlighter highlighter = highlighter(start, end);
    highlighter.setErrorStripeTooltip(
        HighlightInfo.newHighlightInfo(type).range(start, end).createUnconditionally());
    return highlighter;
  }
}
