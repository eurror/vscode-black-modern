package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.MarkupModelEx;
import com.intellij.openapi.editor.ex.RangeHighlighterEx;
import com.intellij.openapi.editor.impl.DocumentMarkupModel;
import com.intellij.openapi.editor.impl.event.MarkupModelListener;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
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
                repaintGlowBleed(event.getOffset(), event.getOffset() + event.getNewLength());
              }
            },
            this);
    MarkupModelListener markupListener =
        new MarkupModelListener() {
          @Override
          public void afterAdded(@NotNull RangeHighlighterEx highlighter) {
            repaintIfRecolors(highlighter);
          }

          @Override
          public void beforeRemoved(@NotNull RangeHighlighterEx highlighter) {
            repaintIfRecolors(highlighter);
          }

          @Override
          public void attributesChanged(
              @NotNull RangeHighlighterEx highlighter,
              boolean renderersChanged,
              boolean fontStyleOrColorChanged) {
            if (fontStyleOrColorChanged) repaintIfRecolors(highlighter);
          }
        };
    editor.getMarkupModel().addMarkupModelListener(this, markupListener);
    MarkupModelEx documentMarkup =
        (MarkupModelEx)
            DocumentMarkupModel.forDocument(editor.getDocument(), editor.getProject(), true);
    documentMarkup.addMarkupModelListener(this, markupListener);
  }

  private static boolean coversDocument(RangeHighlighter highlighter, int length) {
    return highlighter.isValid()
        && highlighter.getStartOffset() == 0
        && highlighter.getEndOffset() == length;
  }

  private static int lineStart(Document document, int offset) {
    return document.getLineStartOffset(document.getLineNumber(offset));
  }

  static int glowInvalidationPadding(boolean rainyNoir, int configuredRadius) {
    int radius = rainyNoir ? EffectsSettings.MAX_RADIUS : configuredRadius;
    return GlowAtlas.padding(radius);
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

  private void repaintIfRecolors(RangeHighlighterEx highlighter) {
    if (highlighter.getCustomRenderer() != null || !glowVisible()) return;
    TextAttributes attributes = highlighter.getTextAttributes(editor.getColorsScheme());
    if (attributes == null || attributes.getForegroundColor() == null) return;
    repaintGlowBleed(highlighter.getStartOffset(), highlighter.getEndOffset());
  }

  private boolean glowVisible() {
    return editor.getContentComponent().isShowing() && settings.glowActive(editor);
  }

  private void repaintGlowBleed(int startOffset, int endOffset) {
    if (!glowVisible()) return;
    synchronized (this) {
      boolean scheduled = dirtyStart <= dirtyEnd;
      dirtyStart = Math.min(dirtyStart, startOffset);
      dirtyEnd = Math.max(dirtyEnd, endOffset);
      if (scheduled) return;
    }
    ApplicationManager.getApplication().invokeLater(this::flushGlowBleed, o -> editor.isDisposed());
  }

  private void flushGlowBleed() {
    int startOffset;
    int endOffset;
    synchronized (this) {
      startOffset = dirtyStart;
      endOffset = dirtyEnd;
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
    int padding =
        glowInvalidationPadding(
            settings.rainyNoirActive(editor) || settings.neonOverdriveActive(editor),
            settings.glowRadius());
    JComponent component = editor.getContentComponent();
    Rectangle dirty =
        new Rectangle(0, top - padding, component.getWidth(), bottom - top + 2 * padding)
            .intersection(editor.getScrollingModel().getVisibleArea());
    if (!dirty.isEmpty()) component.repaint(dirty);
  }
}
