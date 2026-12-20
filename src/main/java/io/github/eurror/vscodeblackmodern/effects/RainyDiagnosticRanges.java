package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.MarkupModelEx;
import com.intellij.openapi.editor.ex.RangeHighlighterEx;
import com.intellij.openapi.editor.impl.DocumentMarkupModel;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.util.TextRange;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Reads only IntelliJ's semantic daemon diagnostic metadata, never effect colors or stripe colors.
 */
final class RainyDiagnosticRanges {
  private RainyDiagnosticRanges() {}

  static boolean isError(RangeHighlighter highlighter) {
    return matchingInfo(highlighter, info -> HighlightSeverity.ERROR.equals(info.getSeverity()))
        != null;
  }

  static boolean isWarning(RangeHighlighter highlighter) {
    return matchingInfo(
            highlighter,
            info ->
                HighlightSeverity.WARNING.equals(info.getSeverity())
                    || HighlightSeverity.WEAK_WARNING.equals(info.getSeverity()))
        != null;
  }

  static boolean hasSemanticInfo(RangeHighlighter highlighter) {
    return highlighter != null && HighlightInfo.fromRangeHighlighter(highlighter) != null;
  }

  static List<TextRange> errors(EditorEx editor, int start, int end) {
    return ranges(editor, start, end, info -> HighlightSeverity.ERROR.equals(info.getSeverity()));
  }

  static List<TextRange> warnings(EditorEx editor, int start, int end) {
    return ranges(
        editor,
        start,
        end,
        info ->
            HighlightSeverity.WARNING.equals(info.getSeverity())
                || HighlightSeverity.WEAK_WARNING.equals(info.getSeverity()));
  }

  private static List<TextRange> ranges(
      EditorEx editor, int start, int end, Predicate<HighlightInfo> isTargetSeverity) {
    if (editor == null || start < 0 || end <= start) return List.of();
    List<TextRange> ranges = new ArrayList<>();
    collect(editor.getMarkupModel(), start, end, ranges, isTargetSeverity);
    MarkupModelEx documentMarkup =
        (MarkupModelEx)
            DocumentMarkupModel.forDocument(editor.getDocument(), editor.getProject(), true);
    collect(documentMarkup, start, end, ranges, isTargetSeverity);
    ranges.sort(Comparator.comparingInt(TextRange::getStartOffset));
    if (ranges.size() < 2) return List.copyOf(ranges);
    List<TextRange> merged = new ArrayList<>(ranges.size());
    int from = ranges.getFirst().getStartOffset();
    int to = ranges.getFirst().getEndOffset();
    for (int i = 1; i < ranges.size(); i++) {
      TextRange range = ranges.get(i);
      if (range.getStartOffset() <= to) {
        to = Math.max(to, range.getEndOffset());
      } else {
        merged.add(new TextRange(from, to));
        from = range.getStartOffset();
        to = range.getEndOffset();
      }
    }
    merged.add(new TextRange(from, to));
    return List.copyOf(merged);
  }

  private static void collect(
      MarkupModelEx model,
      int start,
      int end,
      List<TextRange> sink,
      Predicate<HighlightInfo> isTargetSeverity) {
    model.processRangeHighlightersOverlappingWith(
        start,
        end,
        highlighter -> {
          HighlightInfo info = matchingInfo(highlighter, isTargetSeverity);
          if (info == null) return true;
          int from = Math.max(start, Math.max(highlighter.getStartOffset(), info.getStartOffset()));
          int to = Math.min(end, Math.min(highlighter.getEndOffset(), info.getEndOffset()));
          if (from < to) sink.add(new TextRange(from, to));
          return true;
        });
  }

  private static HighlightInfo matchingInfo(
      RangeHighlighter highlighter, Predicate<HighlightInfo> isTargetSeverity) {
    if (highlighter == null) return null;
    HighlightInfo info = HighlightInfo.fromRangeHighlighter(highlighter);
    return info != null && isTargetSeverity.test(info) ? info : null;
  }
}
