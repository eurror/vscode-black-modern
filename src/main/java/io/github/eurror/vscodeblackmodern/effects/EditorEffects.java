package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.RangeHighlighterEx;
import com.intellij.openapi.editor.impl.event.MarkupModelListener;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Font;
import java.awt.Rectangle;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;

final class EditorEffects implements Disposable {
  private final EditorEx editor;
  private final EffectsSettings settings;
  private final CustomHighlighterRenderer glowRenderer;
  private final CustomHighlighterRenderer gradientRenderer;
  private RangeHighlighter glowHighlighter;
  private RangeHighlighter gradientHighlighter;
  private int dirtyStart = Integer.MAX_VALUE;
  private int dirtyEnd = Integer.MIN_VALUE;
  private boolean fullLine;

  EditorEffects(EditorEx editor, EffectsSettings settings, GlowAtlas atlas) {
    this.editor = editor;
    this.settings = settings;
    SharedFrame sharedFrame = new SharedFrame();
    this.glowRenderer = new GlowRenderer(settings, atlas, sharedFrame);
    this.gradientRenderer = new GradientRenderer(settings, sharedFrame);
    installHighlighters();
    editor
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void documentChanged(@NotNull DocumentEvent event) {
                ensureHighlightersCoverDocument();
                repaintGlowBleed(event.getOffset(), event.getOffset() + event.getNewLength(), true);
              }
            },
            this);
    MarkupModelListener markupListener =
        new MarkupModelListener() {
          @Override
          public void afterAdded(@NotNull RangeHighlighterEx highlighter) {
            repaintIfRecolors(highlighter, false);
          }

          @Override
          public void beforeRemoved(@NotNull RangeHighlighterEx highlighter) {
            repaintIfRecolors(highlighter, false);
          }

          @Override
          public void attributesChanged(
              @NotNull RangeHighlighterEx highlighter,
              boolean renderersChanged,
              boolean fontStyleOrColorChanged) {
            if (fontStyleOrColorChanged) repaintIfRecolors(highlighter, true);
          }
        };
    editor.getMarkupModel().addMarkupModelListener(this, markupListener);
    DiagnosticRanges.documentMarkup(editor).addMarkupModelListener(this, markupListener);
  }

  private static boolean coversDocument(RangeHighlighter highlighter, int length) {
    return highlighter.isValid()
        && highlighter.getStartOffset() == 0
        && highlighter.getEndOffset() == length;
  }

  private static int lineStart(Document document, int offset) {
    return document.getLineStartOffset(document.getLineNumber(offset));
  }

  private static int lineEnd(Document document, int offset) {
    return document.getLineEndOffset(document.getLineNumber(offset));
  }

  @Override
  public void dispose() {
    removeHighlighters();
  }

  private void installHighlighters() {
    glowHighlighter = addDocumentWideHighlighter(glowRenderer);
    gradientHighlighter = addDocumentWideHighlighter(gradientRenderer);
  }

  private RangeHighlighter addDocumentWideHighlighter(CustomHighlighterRenderer renderer) {
    RangeHighlighter highlighter =
        editor
            .getMarkupModel()
            .addRangeHighlighter(
                null,
                0,
                editor.getDocument().getTextLength(),
                HighlighterLayer.FIRST,
                HighlighterTargetArea.EXACT_RANGE);
    highlighter.setGreedyToLeft(true);
    highlighter.setGreedyToRight(true);
    highlighter.setCustomRenderer(renderer);
    return highlighter;
  }

  private void removeHighlighters() {
    if (editor.isDisposed()) return;
    for (RangeHighlighter highlighter :
        new RangeHighlighter[] {glowHighlighter, gradientHighlighter}) {
      if (highlighter != null && highlighter.isValid())
        editor.getMarkupModel().removeHighlighter(highlighter);
    }
  }

  private void ensureHighlightersCoverDocument() {
    int length = editor.getDocument().getTextLength();
    if (coversDocument(glowHighlighter, length) && coversDocument(gradientHighlighter, length))
      return;
    removeHighlighters();
    installHighlighters();
  }

  private void repaintIfRecolors(RangeHighlighterEx highlighter, boolean styleMayHaveChanged) {
    if (highlighter.getCustomRenderer() != null || !editor.getContentComponent().isShowing())
      return;
    TextAttributes attributes = highlighter.getTextAttributes(editor.getColorsScheme());
    if (attributes == null || attributes.getForegroundColor() == null) return;
    repaintGlowBleed(
        highlighter.getStartOffset(),
        highlighter.getEndOffset(),
        styleMayHaveChanged
            || attributes.getFontType() != Font.PLAIN
            || highlighter.getTargetArea() != HighlighterTargetArea.EXACT_RANGE);
  }

  private void repaintGlowBleed(int startOffset, int endOffset, boolean layoutMayChange) {
    if (!editor.getContentComponent().isShowing()
        || !RenderProfile.forEditor(editor, settings).glowActive()) return;
    synchronized (this) {
      boolean scheduled = dirtyStart <= dirtyEnd;
      dirtyStart = Math.min(dirtyStart, startOffset);
      dirtyEnd = Math.max(dirtyEnd, endOffset);
      fullLine |= layoutMayChange;
      if (scheduled) return;
    }
    ApplicationManager.getApplication().invokeLater(this::flushGlowBleed, _ -> editor.isDisposed());
  }

  private void flushGlowBleed() {
    int startOffset;
    int endOffset;
    boolean repaintLine;
    synchronized (this) {
      startOffset = dirtyStart;
      endOffset = dirtyEnd;
      repaintLine = fullLine;
      fullLine = false;
      dirtyStart = Integer.MAX_VALUE;
      dirtyEnd = Integer.MIN_VALUE;
    }
    Document document = editor.getDocument();
    int length = document.getTextLength();
    int from = Math.clamp(startOffset, 0, length);
    int to = Math.clamp(endOffset, from, length);
    int top = editor.visualLineToY(editor.offsetToVisualLine(lineStart(document, from), false));
    int bottom =
        editor.visualLineToY(editor.offsetToVisualLine(lineEnd(document, to), true))
            + editor.getLineHeight();
    int padding = RenderProfile.forEditor(editor, settings).glowPadding();
    JComponent component = editor.getContentComponent();
    Rectangle dirty =
        new Rectangle(0, top - padding, component.getWidth(), bottom - top + 2 * padding)
            .intersection(editor.getScrollingModel().getVisibleArea());
    if (dirty.isEmpty()) return;
    if (!repaintLine) dirty = recolorBounds(editor, from, to, padding, dirty);
    if (!dirty.isEmpty()) component.repaint(dirty);
  }

  static Rectangle recolorBounds(EditorEx editor, int from, int to, int padding, Rectangle strip) {
    Document document = editor.getDocument();
    int start = lineStart(document, from);
    int end = lineEnd(document, from);
    if (to > end
        || end - start > VisibleText.LONG_LINE_CHARS
        || editor.getColorsScheme().isUseLigatures()
        || !editor.getFoldingModel().getRegionsOverlappingWith(start, end).isEmpty()
        || !editor.getSoftWrapModel().getSoftWrapsForRange(start, end).isEmpty()
        || !editor.getInlayModel().getInlineElementsInRange(start, end).isEmpty()) return strip;
    CharSequence text = document.getCharsSequence();
    for (int i = start; i < end; i++) {
      if (text.charAt(i) > 0x7f) return strip;
    }
    // Recoloring can split or join glow words, so include both neighboring fragments.
    while (from > start && !Character.isWhitespace(text.charAt(from - 1))) from--;
    while (to < end && !Character.isWhitespace(text.charAt(to))) to++;
    int margin = padding + 2 * editor.getLineHeight();
    int left = editor.offsetToXY(from).x - margin;
    int right = editor.offsetToXY(to).x + margin;
    return strip.intersection(new Rectangle(left, strip.y, right - left, strip.height));
  }
}
