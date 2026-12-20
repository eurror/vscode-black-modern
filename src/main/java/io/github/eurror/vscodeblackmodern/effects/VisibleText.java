package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.VisualPosition;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.util.TextRange;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record VisibleText(List<TextRange> spans, List<Integer> chunkCuts, List<FoldRegion> folds) {
  static final int MAX_FRAME_CHARS = 64 * 1024;
  private static final int MAX_SPARSE_VISUAL_LINES = 256;
  private static final int MAX_SPARSE_FOLDS = 256;
  static final int LONG_LINE_CHARS = 1024;
  private static final int LINE_CHUNK_CHARS = 512;
  private static final int MAX_VISIBLE_CHUNKS = 8;

  static VisibleText collect(EditorEx editor, CharSequence text, Rectangle area) {
    int firstLine = editor.yToVisualLine(Math.max(0, area.y));
    int lastLine = editor.yToVisualLine(area.y + area.height);
    int from = editor.visualPositionToOffset(new VisualPosition(firstLine, 0));
    int end =
        Math.min(text.length(), editor.visualPositionToOffset(new VisualPosition(lastLine + 1, 0)));
    if (end <= from) return new VisibleText(List.of(), List.of(), List.of());
    List<FoldRegion> folds = collapsedFolds(editor, from, end);
    boolean dense = end - from <= MAX_FRAME_CHARS && !hasLongLine(editor.getDocument(), from, end);
    if (dense && folds.isEmpty())
      return new VisibleText(List.of(new TextRange(from, end)), List.of(), folds);
    SpanBuilder builder = new SpanBuilder(folds);
    if (dense) {
      builder.addUnfolded(from, end);
      return new VisibleText(builder.spans, List.of(), folds);
    }

    List<Integer> cuts = new ArrayList<>();
    for (int line = firstLine;
        line <= lastLine
            && line - firstLine < MAX_SPARSE_VISUAL_LINES
            && from < text.length()
            && builder.remaining > 0;
        line++) {
      int to = editor.visualPositionToOffset(new VisualPosition(line + 1, 0));
      int start = from;
      from = to;
      if (to - start > LONG_LINE_CHARS) {
        int y = editor.visualLineToY(line);
        int first = chunkOf(text, start, to, offsetAt(editor, area.x, y) - 1);
        int last = chunkOf(text, start, to, offsetAt(editor, area.x + area.width, y) + 1);
        if (last - first <= MAX_VISIBLE_CHUNKS) {
          for (int chunk = first + 1; chunk <= last; chunk++)
            cuts.add(chunkCut(text, start, to, chunk));
          builder.addUnfolded(
              chunkCut(text, start, to, first), chunkCut(text, start, to, last + 1));
          continue;
        }
      }
      builder.addUnfolded(start, to);
    }
    return new VisibleText(builder.spans, cuts, folds);
  }

  private static List<FoldRegion> collapsedFolds(EditorEx editor, int from, int to) {
    List<FoldRegion> overlapping = editor.getFoldingModel().getRegionsOverlappingWith(from, to);
    if (overlapping.isEmpty()) return List.of();
    List<FoldRegion> collapsed = new ArrayList<>();
    for (FoldRegion fold : overlapping) {
      if (!fold.isExpanded()) collapsed.add(fold);
    }
    if (collapsed.size() > 1) collapsed.sort(Comparator.comparingInt(FoldRegion::getStartOffset));
    return collapsed;
  }

  private static boolean hasLongLine(Document document, int start, int end) {
    int first = document.getLineNumber(start);
    int last = document.getLineNumber(end - 1);
    if (last - first > MAX_SPARSE_VISUAL_LINES) return true;
    for (int line = first; line <= last; line++) {
      if (document.getLineEndOffset(line) - document.getLineStartOffset(line) > LONG_LINE_CHARS)
        return true;
    }
    return false;
  }

  private static int offsetAt(EditorEx editor, int x, int y) {
    return editor.visualPositionToOffset(editor.xyToVisualPosition(new Point(Math.max(0, x), y)));
  }

  private static int chunkOf(CharSequence text, int from, int to, int offset) {
    int chunk = Math.max(0, offset - from) / LINE_CHUNK_CHARS;
    return chunk > 0 && chunkCut(text, from, to, chunk) > offset ? chunk - 1 : chunk;
  }

  // Keep boundaries independent of the clip so partial repaints use the same gradients.
  private static int chunkCut(CharSequence text, int from, int to, int chunk) {
    if (chunk <= 0) return from;
    int grid = from + chunk * LINE_CHUNK_CHARS;
    if (grid >= to) return to;
    for (int i = grid, limit = Math.min(to, grid + LINE_CHUNK_CHARS); i < limit; i++) {
      if (Character.isWhitespace(text.charAt(i))) return i;
    }
    return grid;
  }

  private static final class SpanBuilder {
    private final List<TextRange> spans = new ArrayList<>();
    private final List<FoldRegion> folds;
    private int nextFold;
    private int splits;
    private int remaining = MAX_FRAME_CHARS;

    SpanBuilder(List<FoldRegion> folds) {
      this.folds = folds;
    }

    void addUnfolded(int from, int to) {
      int cursor = from;
      while (nextFold < folds.size() && splits < MAX_SPARSE_FOLDS) {
        FoldRegion fold = folds.get(nextFold);
        if (fold.getStartOffset() >= to) break;
        // Skip small folds in-place rather than restarting the lexer on either side.
        if (fold.getEndOffset() <= cursor
            || fold.getEndOffset() - fold.getStartOffset() <= LONG_LINE_CHARS) {
          nextFold++;
          continue;
        }
        if (fold.getStartOffset() > cursor) add(cursor, fold.getStartOffset());
        cursor = fold.getEndOffset();
        if (cursor > to) return;
        nextFold++;
        splits++;
      }
      add(cursor, to);
    }

    private void add(int start, int end) {
      int length = end - start;
      if (length <= 0 || length > remaining) return;
      remaining -= length;
      if (!spans.isEmpty() && spans.getLast().getEndOffset() == start)
        start = spans.removeLast().getStartOffset();
      spans.add(new TextRange(start, end));
    }
  }
}
