package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.ui.UISettings;
import com.intellij.openapi.editor.Caret;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.Inlay;
import com.intellij.openapi.editor.SoftWrap;
import com.intellij.openapi.editor.VisualPosition;
import com.intellij.openapi.editor.colors.EditorColors;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.colors.FontPreferences;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.MarkupModelEx;
import com.intellij.openapi.editor.ex.RangeHighlighterEx;
import com.intellij.openapi.editor.highlighter.HighlighterIterator;
import com.intellij.openapi.editor.impl.ComplementaryFontsRegistry;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.util.TextRange;
import java.awt.Color;
import java.awt.Font;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Point2D;
import java.text.Bidi;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

final class TextRuns {
  static final int MAX_FRAME_CHARS = 64 * 1024;
  private static final int ASCII_CACHE_SIZE = 128;
  private static final int MAX_SPARSE_VISUAL_LINES = 256;
  private static final int MAX_SPARSE_FOLDS = 256;
  private static final int LONG_LINE_CHARS = 1024;
  private static final int LINE_CHUNK_CHARS = 512;
  private static final int MAX_VISIBLE_CHUNKS = 8;

  record Run(
      int start,
      int end,
      Font font,
      Color color,
      float x,
      float baseline,
      GlyphVector glyphs,
      boolean exact) {
    GlyphVector singleGlyph(CharSequence text, int index, FontRenderContext frc) {
      int code = glyphs.getGlyphCode(index);
      int from = start + glyphs.getGlyphCharIndex(index);
      int to =
          index + 1 < glyphs.getNumGlyphs() ? start + glyphs.getGlyphCharIndex(index + 1) : end;
      if (from < to) {
        GlyphVector fromChars = font.createGlyphVector(frc, text.subSequence(from, to).toString());
        if (fromChars.getNumGlyphs() == 1 && fromChars.getGlyphCode(0) == code) return fromChars;
      }
      return font.createGlyphVector(frc, new int[] {code});
    }
  }

  private record TokenRange(int start, int end, BitSet tokenStarts) {}

  record Frame(
      CharSequence text,
      int start,
      List<Run> runs,
      BitSet tokenStarts,
      List<TokenRange> ranges,
      List<TextRange> diagnosticErrors,
      List<TextRange> diagnosticWarnings) {
    static final Frame EMPTY =
        new Frame("", 0, List.of(), new BitSet(), List.of(), List.of(), List.of());

    boolean isTokenStart(int offset) {
      if (ranges.isEmpty()) return tokenStarts.get(offset - start);
      int low = 0;
      int high = ranges.size() - 1;
      while (low <= high) {
        int mid = (low + high) >>> 1;
        TokenRange range = ranges.get(mid);
        if (offset < range.start()) high = mid - 1;
        else if (offset >= range.end()) low = mid + 1;
        else return range.tokenStarts().get(offset - range.start());
      }
      return false;
    }

    boolean isDiagnosticError(int offset) {
      return contains(diagnosticErrors, offset);
    }

    boolean isDiagnosticWarning(int offset) {
      return contains(diagnosticWarnings, offset);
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
  }

  private record Span(int start, int end) {}

  private static final class SpanBuilder {
    private final List<Span> spans = new ArrayList<>();
    private int remaining = MAX_FRAME_CHARS;

    void add(int start, int end) {
      int length = end - start;
      if (length <= 0 || length > remaining) return;
      remaining -= length;
      if (!spans.isEmpty() && spans.getLast().end() == start) {
        Span previous = spans.removeLast();
        spans.add(new Span(previous.start(), end));
      } else {
        spans.add(new Span(start, end));
      }
    }
  }

  private final EditorEx editor;
  private final CharSequence text;
  private final int start;
  private final int end;
  private final Color[] foreground;
  private final int[] fontStyle;
  private final BitSet tokenStarts;
  private final BitSet excluded;
  private final BitSet folded;
  private final BitSet layoutBreaks;
  private final FontPreferences fontPreferences;
  private final FontRenderContext frc;
  private final boolean rainyNoir;
  private final Font[][] asciiFonts = new Font[4][];
  private final Map<Integer, Font> otherFonts = new HashMap<>();

  private TextRuns(
      EditorEx editor,
      CharSequence text,
      int start,
      int end,
      FontRenderContext frc,
      boolean rainyNoir) {
    this.editor = editor;
    this.text = text;
    this.start = start;
    this.end = end;
    this.frc = frc;
    this.rainyNoir = rainyNoir;
    int length = end - start;
    foreground = new Color[length];
    fontStyle = new int[length];
    tokenStarts = new BitSet(length + 1);
    excluded = new BitSet(length);
    folded = new BitSet(length);
    layoutBreaks = new BitSet(length);
    fontPreferences = editor.getColorsScheme().getFontPreferences();
  }

  static @NotNull FontRenderContext editorContext(@NotNull FontRenderContext context) {
    Object fractionalMetrics = UISettings.getEditorFractionalMetricsHint();
    if (context.getFractionalMetricsHint() == fractionalMetrics) return context;
    return new FontRenderContext(
        context.getTransform(), context.getAntiAliasingHint(), fractionalMetrics);
  }

  static @NotNull Frame collect(
      @NotNull EditorEx editor, @NotNull Rectangle area, @NotNull FontRenderContext frc) {
    return collect(editor, area, frc, false);
  }

  static @NotNull Frame collect(
      @NotNull EditorEx editor,
      @NotNull Rectangle area,
      @NotNull FontRenderContext frc,
      boolean collectDiagnosticErrors) {
    CharSequence text = editor.getDocument().getImmutableCharSequence();
    if (text.isEmpty() || area.isEmpty()) return Frame.EMPTY;
    int firstLine = editor.yToVisualLine(Math.max(0, area.y));
    int lastLine = editor.yToVisualLine(area.y + area.height);
    int start = editor.visualPositionToOffset(new VisualPosition(firstLine, 0));
    int end =
        Math.min(text.length(), editor.visualPositionToOffset(new VisualPosition(lastLine + 1, 0)));
    if (end <= start) return Frame.EMPTY;
    if (end - start > MAX_FRAME_CHARS || hasLongLine(editor.getDocument(), start, end))
      return collectSparse(editor, text, area, frc, firstLine, lastLine, collectDiagnosticErrors);
    TextRuns collector = new TextRuns(editor, text, start, end, frc, collectDiagnosticErrors);
    collector.resolveAttributes();
    collector.excludeSelectionWithOwnForeground();
    collector.resolveLayoutBreaks();
    return new Frame(
        text,
        start,
        collector.buildRuns(area),
        collector.tokenStarts,
        List.of(),
        collectDiagnosticErrors ? RainyDiagnosticRanges.errors(editor, start, end) : List.of(),
        collectDiagnosticErrors ? RainyDiagnosticRanges.warnings(editor, start, end) : List.of());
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

  private static Frame collectSparse(
      EditorEx editor,
      CharSequence text,
      Rectangle area,
      FontRenderContext frc,
      int firstLine,
      int lastLine,
      boolean collectDiagnosticErrors) {
    SpanBuilder builder = new SpanBuilder();
    List<Integer> chunkCuts = new ArrayList<>();
    int from = editor.visualPositionToOffset(new VisualPosition(firstLine, 0));
    for (int line = firstLine, count = 0;
        line <= lastLine && from < text.length() && count < MAX_SPARSE_VISUAL_LINES;
        line++, count++) {
      int to = editor.visualPositionToOffset(new VisualPosition(line + 1, 0));
      if (to - from <= LONG_LINE_CHARS) {
        addUnfolded(editor, builder, from, to);
      } else {
        int y = editor.visualLineToY(line);
        int first = chunkOf(text, from, to, offsetAt(editor, area.x, y) - 1);
        int last = chunkOf(text, from, to, offsetAt(editor, area.x + area.width, y) + 1);
        if (last - first > MAX_VISIBLE_CHUNKS) {
          addUnfolded(editor, builder, from, to);
          from = to;
          continue;
        }
        for (int chunk = first + 1; chunk <= last; chunk++)
          chunkCuts.add(chunkCut(text, from, to, chunk));
        addUnfolded(
            editor, builder, chunkCut(text, from, to, first), chunkCut(text, from, to, last + 1));
      }
      from = to;
      if (builder.remaining == 0) break;
    }
    List<Run> runs = new ArrayList<>();
    List<TokenRange> ranges = new ArrayList<>();
    List<TextRange> diagnosticErrors = new ArrayList<>();
    List<TextRange> diagnosticWarnings = new ArrayList<>();
    for (Span span : builder.spans) {
      TextRuns collector =
          new TextRuns(editor, text, span.start(), span.end(), frc, collectDiagnosticErrors);
      collector.resolveAttributes();
      collector.excludeSelectionWithOwnForeground();
      collector.resolveLayoutBreaks();
      collector.markChunkCuts(chunkCuts);
      runs.addAll(collector.buildRuns(area));
      ranges.add(new TokenRange(span.start(), span.end(), collector.tokenStarts));
      if (collectDiagnosticErrors) {
        diagnosticErrors.addAll(RainyDiagnosticRanges.errors(editor, span.start(), span.end()));
        diagnosticWarnings.addAll(RainyDiagnosticRanges.warnings(editor, span.start(), span.end()));
      }
    }
    if (runs.isEmpty()) return Frame.EMPTY;
    diagnosticErrors.sort(Comparator.comparingInt(TextRange::getStartOffset));
    diagnosticWarnings.sort(Comparator.comparingInt(TextRange::getStartOffset));
    return new Frame(
        text,
        0,
        runs,
        new BitSet(),
        ranges,
        List.copyOf(diagnosticErrors),
        List.copyOf(diagnosticWarnings));
  }

  private static void addUnfolded(EditorEx editor, SpanBuilder builder, int from, int to) {
    if (to - from <= MAX_FRAME_CHARS) {
      builder.add(from, to);
      return;
    }
    List<FoldRegion> overlapping = editor.getFoldingModel().getRegionsOverlappingWith(from, to);
    if (overlapping.size() > MAX_SPARSE_FOLDS) return;
    List<FoldRegion> folds = new ArrayList<>(overlapping);
    folds.removeIf(FoldRegion::isExpanded);
    folds.sort(Comparator.comparingInt(FoldRegion::getStartOffset));
    int cursor = from;
    for (FoldRegion fold : folds) {
      int foldStart = Math.clamp(fold.getStartOffset(), from, to);
      int foldEnd = Math.clamp(fold.getEndOffset(), from, to);
      if (foldStart > cursor) builder.add(cursor, foldStart);
      cursor = Math.max(cursor, foldEnd);
    }
    builder.add(cursor, to);
  }

  private static int offsetAt(EditorEx editor, int x, int y) {
    return editor.visualPositionToOffset(editor.xyToVisualPosition(new Point(Math.max(0, x), y)));
  }

  private static int chunkOf(CharSequence text, int from, int to, int offset) {
    int chunk = Math.max(0, offset - from) / LINE_CHUNK_CHARS;
    return chunk > 0 && chunkCut(text, from, to, chunk) > offset ? chunk - 1 : chunk;
  }

  private static int chunkCut(CharSequence text, int from, int to, int chunk) {
    if (chunk <= 0) return from;
    int grid = from + chunk * LINE_CHUNK_CHARS;
    if (grid >= to) return to;
    for (int i = grid, limit = Math.min(to, grid + LINE_CHUNK_CHARS); i < limit; i++) {
      if (Character.isWhitespace(text.charAt(i))) return i;
    }
    return grid;
  }

  private void markChunkCuts(List<Integer> chunkCuts) {
    for (int cut : chunkCuts) {
      if (cut <= start || cut >= end) continue;
      layoutBreaks.set(cut - start);
      tokenStarts.set(cut - start);
    }
  }

  private void resolveAttributes() {
    EditorColorsScheme scheme = editor.getColorsScheme();
    Arrays.fill(foreground, scheme.getDefaultForeground());
    BitSet lexerForeground = new BitSet(foreground.length);
    HighlighterIterator iterator = editor.getHighlighter().createIterator(start);
    while (!iterator.atEnd() && iterator.getStart() < end) {
      int from = Math.max(iterator.getStart(), start) - start;
      int to = Math.min(iterator.getEnd(), end) - start;
      tokenStarts.set(from);
      TextAttributes attributes = iterator.getTextAttributes();
      if (attributes != null && from < to) {
        if (attributes.getForegroundColor() != null) {
          Arrays.fill(foreground, from, to, attributes.getForegroundColor());
          lexerForeground.set(from, to);
        }
        Arrays.fill(fontStyle, from, to, attributes.getFontType());
      }
      iterator.advance();
    }

    List<RangeHighlighterEx> highlighters = new ArrayList<>();
    collectForegroundHighlighters(editor.getFilteredDocumentMarkupModel(), scheme, highlighters);
    collectForegroundHighlighters(editor.getMarkupModel(), scheme, highlighters);
    highlighters.sort(Comparator.comparingInt(RangeHighlighterEx::getLayer));
    for (RangeHighlighterEx highlighter : highlighters) {
      int from = Math.max(highlighter.getStartOffset(), start) - start;
      int to = Math.min(highlighter.getEndOffset(), end) - start;
      if (from >= to) continue;
      TextAttributes attributes = highlighter.getTextAttributes(scheme);
      if (attributes == null) continue;
      boolean belowSyntax = highlighter.getLayer() < HighlighterLayer.SYNTAX;
      Color color = attributes.getForegroundColor();
      if (color != null) {
        for (int i = from; i < to; i++) {
          if (!belowSyntax || !lexerForeground.get(i)) foreground[i] = color;
        }
        tokenStarts.set(from);
        tokenStarts.set(to);
      }
      if (attributes.getFontType() != Font.PLAIN) {
        Arrays.fill(fontStyle, from, to, attributes.getFontType());
      }
    }
  }

  private void collectForegroundHighlighters(
      MarkupModelEx model, EditorColorsScheme scheme, List<RangeHighlighterEx> sink) {
    model.processRangeHighlightersOverlappingWith(
        start,
        end,
        highlighter -> {
          if (highlighter.getTargetArea() == HighlighterTargetArea.EXACT_RANGE
              && highlighter.getCustomRenderer() == null
              && !(rainyNoir && RainyDiagnosticRanges.hasSemanticInfo(highlighter))) {
            TextAttributes attributes = highlighter.getTextAttributes(scheme);
            if (attributes != null
                && (attributes.getForegroundColor() != null
                    || attributes.getFontType() != Font.PLAIN)) {
              sink.add(highlighter);
            }
          }
          return true;
        });
  }

  private void excludeSelectionWithOwnForeground() {
    if (editor.getColorsScheme().getColor(EditorColors.SELECTION_FOREGROUND_COLOR) == null) return;
    for (Caret caret : editor.getCaretModel().getAllCarets()) {
      if (!caret.hasSelection()) continue;
      int from = Math.max(caret.getSelectionStart(), start) - start;
      int to = Math.min(caret.getSelectionEnd(), end) - start;
      if (from < to) excluded.set(from, to);
    }
  }

  private void resolveLayoutBreaks() {
    for (FoldRegion fold : editor.getFoldingModel().getRegionsOverlappingWith(start, end)) {
      if (fold.isExpanded()) continue;
      int from = Math.max(fold.getStartOffset(), start) - start;
      int to = Math.min(fold.getEndOffset(), end) - start;
      if (from < to) folded.set(from, to);
    }
    for (SoftWrap softWrap : editor.getSoftWrapModel().getSoftWrapsForRange(start, end))
      markLayoutBreak(softWrap.getStart());
    for (Inlay<?> inlay : editor.getInlayModel().getInlineElementsInRange(start, end))
      markLayoutBreak(inlay.getOffset());
  }

  private void markLayoutBreak(int offset) {
    if (offset >= start && offset < end) layoutBreaks.set(offset - start);
  }

  private List<Run> buildRuns(Rectangle area) {
    List<Run> runs = new ArrayList<>();
    List<Piece> segment = new ArrayList<>();
    int offset = start;
    while (offset < end) {
      int rel = offset - start;
      if (folded.get(rel)) {
        offset = start + folded.nextClearBit(rel);
        continue;
      }
      if (isBreak(text.charAt(offset)) || excluded.get(rel)) {
        offset++;
        continue;
      }
      int codePoint = Character.codePointAt(text, offset);
      Font font = fontFor(codePoint, fontStyle[rel]);
      Character.UnicodeScript script = significantScript(codePoint);
      int next = offset + Character.charCount(codePoint);
      while (next < end) {
        int r = next - start;
        if (isBreak(text.charAt(next))
            || excluded.get(r)
            || fontStyle[r] != fontStyle[rel]
            || !foreground[r].equals(foreground[rel])
            || layoutBreaks.get(r)
            || folded.get(r)) {
          break;
        }
        int nextCodePoint = Character.codePointAt(text, next);
        if (!fontFor(nextCodePoint, fontStyle[r]).equals(font)) break;
        Character.UnicodeScript nextScript = significantScript(nextCodePoint);
        if (nextScript != null) {
          if (script != null && script != nextScript) break;
          script = nextScript;
        }
        next += Character.charCount(nextCodePoint);
      }
      boolean continuesSegment =
          !segment.isEmpty() && segment.getLast().to() == offset && !layoutBreaks.get(rel);
      if (!continuesSegment) flushSegment(segment, area, runs);
      segment.add(new Piece(offset, next, font, foreground[rel]));
      offset = next;
    }
    flushSegment(segment, area, runs);
    return runs;
  }

  private record Piece(int from, int to, Font font, Color color) {}

  private void flushSegment(List<Piece> segment, Rectangle area, List<Run> sink) {
    if (segment.isEmpty()) return;
    try {
      Point2D origin = editor.offsetToPoint2D(segment.getFirst().from(), true, false);
      double top = origin.getY();
      if (top > area.getMaxY() || top + editor.getLineHeight() < area.y) return;
      float baseline = (float) (top + editor.getAscent());
      List<Run> laidOut = new ArrayList<>(segment.size());
      double x = origin.getX();
      for (Piece piece : segment) {
        GlyphVector glyphs = shape(piece);
        if (glyphs == null) {
          laidOut = null;
          break;
        }
        laidOut.add(
            new Run(
                piece.from(),
                piece.to(),
                piece.font(),
                piece.color(),
                (float) x,
                baseline,
                glyphs,
                true));
        x += glyphs.getGlyphPosition(glyphs.getNumGlyphs()).getX();
      }
      double expectedEnd = editor.offsetToPoint2D(segment.getLast().to(), false, true).getX();
      if (laidOut != null && Math.abs(expectedEnd - x) < 0.5) {
        for (Run run : laidOut) {
          if (!isBlank(run.start(), run.end())) sink.add(run);
        }
        return;
      }
      for (Piece piece : segment) {
        Run run = layoutAlone(piece, baseline);
        if (run != null && !isBlank(run.start(), run.end())) sink.add(run);
      }
    } finally {
      segment.clear();
    }
  }

  private Run layoutAlone(Piece piece, float baseline) {
    GlyphVector glyphs = shape(piece);
    if (glyphs == null) return null;
    float x = (float) editor.offsetToPoint2D(piece.from(), true, false).getX();
    double expectedWidth = editor.offsetToPoint2D(piece.to(), false, true).getX() - x;
    double actualWidth = glyphs.getGlyphPosition(glyphs.getNumGlyphs()).getX();
    boolean exact = Math.abs(expectedWidth - actualWidth) < 0.5;
    if (!exact) {
      if (glyphs.getNumGlyphs() != piece.to() - piece.from()) return null;
      for (int i = 0; i < glyphs.getNumGlyphs(); i++) {
        double charX = editor.offsetToPoint2D(piece.from() + i, true, false).getX() - x;
        glyphs.setGlyphPosition(i, new Point2D.Double(charX, 0));
      }
    }
    return new Run(
        piece.from(), piece.to(), piece.font(), piece.color(), x, baseline, glyphs, exact);
  }

  private GlyphVector shape(Piece piece) {
    char[] chars = new char[piece.to() - piece.from()];
    for (int i = 0; i < chars.length; i++) chars[i] = text.charAt(piece.from() + i);
    Font font = piece.font();
    boolean complex =
        font.hasLayoutAttributes()
            || Font.textRequiresLayout(chars, 0, chars.length)
            || hasSurrogates(chars);
    if (complex && Bidi.requiresBidi(chars, 0, chars.length)) return null;
    return complex
        ? font.layoutGlyphVector(frc, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT)
        : font.createGlyphVector(frc, chars);
  }

  private boolean isBlank(int from, int to) {
    for (int i = from; i < to; i++) {
      if (!Character.isWhitespace(text.charAt(i))) return false;
    }
    return true;
  }

  private Font fontFor(int codePoint, int style) {
    int styleIndex = style & 3;
    if (codePoint < ASCII_CACHE_SIZE) {
      Font[] cache = asciiFonts[styleIndex];
      if (cache == null) cache = asciiFonts[styleIndex] = new Font[ASCII_CACHE_SIZE];
      Font font = cache[codePoint];
      if (font == null) font = cache[codePoint] = lookupFont(codePoint, styleIndex);
      return font;
    }
    Integer key = codePoint << 2 | styleIndex;
    Font font = otherFonts.get(key);
    if (font == null) {
      font = lookupFont(codePoint, styleIndex);
      otherFonts.put(key, font);
    }
    return font;
  }

  private Font lookupFont(int codePoint, int styleIndex) {
    return ComplementaryFontsRegistry.getFontAbleToDisplay(
            codePoint, styleIndex, fontPreferences, frc)
        .getFont();
  }

  private static boolean isBreak(char c) {
    return c == '\n' || c == '\r' || c == '\t';
  }

  private static boolean hasSurrogates(char[] chars) {
    for (char c : chars) {
      if (Character.isSurrogate(c)) return true;
    }
    return false;
  }

  private static Character.UnicodeScript significantScript(int codePoint) {
    if (codePoint < 0x2ea) return null;
    Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
    return switch (script) {
      case COMMON, INHERITED, UNKNOWN -> null;
      default -> script;
    };
  }
}
