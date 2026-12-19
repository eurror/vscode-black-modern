package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import java.awt.AlphaComposite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Point2D;
import org.jetbrains.annotations.NotNull;

final class GlowRenderer implements CustomHighlighterRenderer {
  private static final int INVISIBLE_GLYPH = 0xFFFF;

  private final EffectsSettings settings;
  private final GlowAtlas atlas;
  private final SharedFrame sharedFrame;
  private final PaintStats stats;

  GlowRenderer(EffectsSettings settings, GlowAtlas atlas, SharedFrame sharedFrame) {
    this.settings = settings;
    this.atlas = atlas;
    this.sharedFrame = sharedFrame;
    this.stats = new PaintStats("glow", atlas);
  }

  @Override
  public void paint(
      @NotNull Editor editor, @NotNull RangeHighlighter highlighter, @NotNull Graphics g) {
    sharedFrame.clear();
    if (!(editor instanceof EditorEx editorEx)
        || !(g instanceof Graphics2D g2)
        || !settings.glowActive(editor)) return;
    Rectangle clip = g2.getClipBounds();
    if (clip == null) return;
    long startNanos = System.nanoTime();
    int radius = settings.glowRadius();
    int padding = GlowAtlas.padding(radius);
    Rectangle area =
        new Rectangle(
            clip.x - padding,
            clip.y - padding,
            clip.width + 2 * padding,
            clip.height + 2 * padding);
    FontRenderContext frc = g2.getFontRenderContext();
    TextRuns.Frame frame = TextRuns.collect(editorEx, area, frc);
    if (settings.gradientActive(editor)) sharedFrame.publish(editorEx, clip, frc, frame);
    double scale = g2.getTransform().getScaleX();
    if (frame.runs().isEmpty() || !(scale > 0)) return;

    Graphics2D gg = (Graphics2D) g2.create();
    int glyphCount = 0;
    boolean pending = false;
    try {
      gg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, settings.glowOpacity()));
      gg.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      gg.scale(1 / scale, 1 / scale);
      for (TextRuns.Run run : frame.runs()) {
        GlyphVector glyphs = run.glyphs();
        float margin = run.font().getSize2D() * 2;
        for (int i = 0, count = glyphs.getNumGlyphs(); i < count; i++) {
          int code = glyphs.getGlyphCode(i);
          if ((code | 1) == INVISIBLE_GLYPH) continue;
          Point2D position = glyphs.getGlyphPosition(i);
          double x = run.x() + position.getX();
          if (x > area.getMaxX() || x + margin < area.x) continue;
          GlowAtlas.Mask mask = atlas.mask(frame.text(), run, i, scale, radius);
          if (mask == GlowAtlas.PENDING) {
            pending = true;
            continue;
          }
          if (mask == null) continue;
          double y = run.baseline() + position.getY();
          gg.drawImage(
              mask.image(),
              (int) Math.round(x * scale) + mask.dx(),
              (int) Math.round(y * scale) + mask.dy(),
              null);
          glyphCount++;
        }
      }
    } finally {
      gg.dispose();
    }
    if (pending) atlas.repaintWhenReady(editor.getContentComponent(), clip);
    stats.record(startNanos, glyphCount);
  }
}
