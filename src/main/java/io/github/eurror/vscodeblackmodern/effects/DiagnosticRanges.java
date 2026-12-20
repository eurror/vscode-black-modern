package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.MarkupModelEx;
import com.intellij.openapi.editor.impl.DocumentMarkupModel;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.util.TextRange;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record DiagnosticRanges(List<TextRange> errors, List<TextRange> warnings) {
  static final DiagnosticRanges EMPTY = new DiagnosticRanges(List.of(), List.of());

  static boolean hasSemanticInfo(RangeHighlighter highlighter) {
    return highlighter != null && HighlightInfo.fromRangeHighlighter(highlighter) != null;
  }

  static MarkupModelEx documentMarkup(EditorEx editor) {
    return (MarkupModelEx)
        DocumentMarkupModel.forDocument(editor.getDocument(), editor.getProject(), true);
  }

  static DiagnosticRanges collect(EditorEx editor, List<TextRange> spans) {
    if (spans.isEmpty()) return EMPTY;
    List<TextRange> errors = new ArrayList<>();
    List<TextRange> warnings = new ArrayList<>();
    MarkupModelEx document = documentMarkup(editor);
    for (TextRange span : spans) {
      collect(editor.getMarkupModel(), span, errors, warnings);
      collect(document, span, errors, warnings);
    }
    return new DiagnosticRanges(merge(errors), merge(warnings));
  }

  private static void collect(
      MarkupModelEx model, TextRange span, List<TextRange> errors, List<TextRange> warnings) {
    model.processRangeHighlightersOverlappingWith(
        span.getStartOffset(),
        span.getEndOffset(),
        highlighter -> {
          HighlightInfo info = HighlightInfo.fromRangeHighlighter(highlighter);
          if (info == null) return true;
          HighlightSeverity severity = info.getSeverity();
          boolean error = HighlightSeverity.ERROR.equals(severity);
          if (!error
              && !HighlightSeverity.WARNING.equals(severity)
              && !HighlightSeverity.WEAK_WARNING.equals(severity)) return true;
          int from =
              Math.max(
                  span.getStartOffset(),
                  Math.max(highlighter.getStartOffset(), info.getStartOffset()));
          int to =
              Math.min(
                  span.getEndOffset(), Math.min(highlighter.getEndOffset(), info.getEndOffset()));
          if (from < to) (error ? errors : warnings).add(new TextRange(from, to));
          return true;
        });
  }

  private static List<TextRange> merge(List<TextRange> ranges) {
    if (ranges.size() < 2) return List.copyOf(ranges);
    ranges.sort(Comparator.comparingInt(TextRange::getStartOffset));
    List<TextRange> merged = new ArrayList<>();
    for (TextRange range : ranges) {
      if (!merged.isEmpty() && merged.getLast().getEndOffset() >= range.getStartOffset()) {
        range = merged.removeLast().union(range);
      }
      merged.add(range);
    }
    return List.copyOf(merged);
  }

  private static boolean contains(List<TextRange> ranges, int offset) {
    int low = 0;
    int high = ranges.size() - 1;
    while (low <= high) {
      int mid = (low + high) >>> 1;
      TextRange range = ranges.get(mid);
      if (offset < range.getStartOffset()) high = mid - 1;
      else if (offset >= range.getEndOffset()) low = mid + 1;
      else return true;
    }
    return false;
  }

  boolean isError(int offset) {
    return contains(errors, offset);
  }

  boolean isWarning(int offset) {
    return contains(warnings, offset);
  }
}
