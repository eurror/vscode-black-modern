package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.ui.UISettings;
import com.intellij.openapi.editor.Caret;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.Inlay;
import com.intellij.openapi.editor.SoftWrap;
import com.intellij.openapi.editor.colors.EditorColors;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.MarkupModelEx;
import com.intellij.openapi.editor.ex.RangeHighlighterEx;
import com.intellij.openapi.editor.highlighter.HighlighterIterator;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.util.TextRange;
import io.github.eurror.vscodeblackmodern.effects.palette.TokenSemantic;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import org.jetbrains.annotations.NotNull;

final class TextRuns {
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
  private final boolean useDiagnostics;

  private TextRuns(EditorEx editor, CharSequence text, TextRange span, boolean useDiagnostics) {
    this.editor = editor;
    this.text = text;
    start = span.getStartOffset();
    end = span.getEndOffset();
    this.useDiagnostics = useDiagnostics;
    int length = end - start;
    foreground = new Color[length];
    fontStyle = new int[length];
    tokenStarts = new BitSet(length + 1);
    excluded = new BitSet(length);
    folded = new BitSet(length);
    layoutBreaks = new BitSet(length);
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
      boolean useDiagnostics) {
    CharSequence text = editor.getDocument().getImmutableCharSequence();
    if (text.isEmpty() || area.isEmpty()) return Frame.EMPTY;
    VisibleText visible = VisibleText.collect(editor, text, area);
    GlyphLayout layout = new GlyphLayout(editor, text, frc, area);
    List<TokenRange> ranges = new ArrayList<>();
    int firstFold = 0;
    for (TextRange span : visible.spans()) {
      TextRuns collector = new TextRuns(editor, text, span, useDiagnostics);
      collector.resolveAttributes();
      collector.excludeSelectionWithOwnForeground();
      while (firstFold < visible.folds().size()
          && visible.folds().get(firstFold).getEndOffset() <= collector.start) firstFold++;
      collector.resolveLayoutBreaks(visible.folds(), firstFold);
      collector.markChunkCuts(visible.chunkCuts());
      collector.buildRuns(layout);
      ranges.add(new TokenRange(collector.start, collector.end, collector.tokenStarts));
    }
    if (layout.runs().isEmpty()) return Frame.EMPTY;
    DiagnosticRanges diagnostics =
        useDiagnostics ? DiagnosticRanges.collect(editor, visible.spans()) : DiagnosticRanges.EMPTY;
    return new Frame(text, layout.runs(), ranges, diagnostics);
  }

  private static boolean isBreak(char c) {
    return c == '\n' || c == '\r' || c == '\t';
  }

  private static Character.UnicodeScript significantScript(int codePoint) {
    if (codePoint < 0x2ea) return null;
    Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
    return switch (script) {
      case COMMON, INHERITED, UNKNOWN -> null;
      default -> script;
    };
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
    BitSet lexerForeground = resolveSyntax();
    applyHighlighters(scheme, lexerForeground);
  }

  private BitSet resolveSyntax() {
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
    return lexerForeground;
  }

  private void applyHighlighters(EditorColorsScheme scheme, BitSet lexerForeground) {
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
              && !(useDiagnostics && DiagnosticRanges.hasSemanticInfo(highlighter))) {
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

  private void resolveLayoutBreaks(List<FoldRegion> folds, int firstFold) {
    for (int i = firstFold; i < folds.size(); i++) {
      FoldRegion fold = folds.get(i);
      if (fold.getStartOffset() >= end) break;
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

  private void buildRuns(GlyphLayout layout) {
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
      Font font = layout.fontFor(codePoint, fontStyle[rel]);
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
        if (!layout.fontFor(nextCodePoint, fontStyle[r]).equals(font)) break;
        Character.UnicodeScript nextScript = significantScript(nextCodePoint);
        if (nextScript != null) {
          if (script != null && script != nextScript) break;
          script = nextScript;
        }
        next += Character.charCount(nextCodePoint);
      }
      layout.append(offset, next, font, foreground[rel], layoutBreaks.get(rel));
      offset = next;
    }
    layout.flush();
  }

  record Run(
      int start,
      int end,
      Font font,
      Color color,
      float x,
      float baseline,
      GlyphVector glyphs,
      boolean exact,
      float[] positions) {
    double advance() {
      return positions[positions.length - 2];
    }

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
      CharSequence text, List<Run> runs, List<TokenRange> ranges, DiagnosticRanges diagnostics) {
    static final Frame EMPTY = new Frame("", List.of(), List.of(), DiagnosticRanges.EMPTY);

    boolean isTokenStart(int offset) {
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
      return diagnostics.isError(offset);
    }

    boolean isSingleWord(Run run) {
      if (!diagnostics.errors().isEmpty()) return false;
      for (TokenRange range : ranges) {
        if (run.start() < range.start() || run.end() > range.end()) continue;
        int next = range.tokenStarts().nextSetBit(run.start() - range.start() + 1);
        if (next >= 0 && next < run.end() - range.start()) return false;
        for (int i = run.start(); i < run.end(); i++) {
          if (Character.isWhitespace(text.charAt(i))) return false;
        }
        return true;
      }
      return false;
    }

    TokenSemantic semanticAt(Run run, int glyphIndex, TokenSemantic base) {
      int offset = run.start() + run.glyphs().getGlyphCharIndex(glyphIndex);
      if (diagnostics.isError(offset)) return TokenSemantic.ERROR;
      return diagnostics.isWarning(offset) ? TokenSemantic.WARNING : base;
    }
  }
}
