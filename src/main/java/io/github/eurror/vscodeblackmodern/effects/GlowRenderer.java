package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.util.ui.UIUtil;
import io.github.eurror.vscodeblackmodern.effects.palette.SemanticPalette;
import io.github.eurror.vscodeblackmodern.effects.palette.TokenSemantic;
import io.github.eurror.vscodeblackmodern.settings.ChristmasGradientPresets;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

final class GlowRenderer implements CustomHighlighterRenderer {
  private static final int INVISIBLE_GLYPH = 0xFFFF;
  private static final int MAX_WORD_GLYPHS = 32;
  private static final int MAX_PENDING_RUN_BOUNDS = 16;
  private static final int MAX_PENDING_RUN_GLYPHS = 256;
  private static final int MAX_TINTED_MASKS = 256;

  private final EffectsSettings settings;
  private final GlowAtlas atlas;
  private final SharedFrame sharedFrame;
  private final PaintStats stats;
  private final Map<TintedMask, BufferedImage> tintedMasks = new HashMap<>();

  GlowRenderer(EffectsSettings settings, GlowAtlas atlas, SharedFrame sharedFrame) {
    this.settings = settings;
    this.atlas = atlas;
    this.sharedFrame = sharedFrame;
    this.stats = new PaintStats("glow", atlas);
  }

  private static boolean inks(CharSequence text, TextRuns.Run run, int[] codes, int index) {
    if ((codes[index] | 1) == INVISIBLE_GLYPH) return false;
    char c = text.charAt(run.start() + run.glyphs().getGlyphCharIndex(index));
    return !Character.isWhitespace(c) && !Character.isSpaceChar(c);
  }

  private static Rectangle pendingBounds(
      TextRuns.Run run, Rectangle clip, int padding, double scale) {
    Rectangle2D bounds = run.glyphs().getVisualBounds();
    double margin = padding + 2 + Math.ceil(2 / scale);
    if (!Double.isFinite(margin)
        || !Double.isFinite(bounds.getMinX())
        || !Double.isFinite(bounds.getMinY())
        || !Double.isFinite(bounds.getMaxX())
        || !Double.isFinite(bounds.getMaxY())) return clip;
    Rectangle2D dirty =
        new Rectangle2D.Double(
            run.x() + bounds.getX() - margin,
            run.baseline() + bounds.getY() - margin,
            bounds.getWidth() + 2 * margin,
            bounds.getHeight() + 2 * margin);
    return dirty.createIntersection(clip).getBounds().intersection(clip);
  }

  @Override
  public void paint(
      @NotNull Editor editor, @NotNull RangeHighlighter highlighter, @NotNull Graphics g) {
    sharedFrame.clear();
    if (!(editor instanceof EditorEx editorEx) || !(g instanceof Graphics2D g2)) return;
    RenderProfile profile = RenderProfile.forEditor(editor, settings);
    if (!profile.glowActive()) return;
    Rectangle clip = g2.getClipBounds();
    if (clip == null) return;
    long startNanos = System.nanoTime();
    int padding = profile.glowPadding();
    Rectangle area = new Rectangle(clip);
    area.grow(padding, padding);
    FontRenderContext frc = TextRuns.editorContext(g2.getFontRenderContext());
    TextRuns.Frame frame = TextRuns.collect(editorEx, area, frc, profile.palette() != null);
    if (profile.gradientActive()) sharedFrame.publish(editorEx, clip, frc, frame);
    double scale = g2.getTransform().getScaleX();
    if (frame.runs().isEmpty() || !(scale > 0)) return;

    Graphics2D gg = (Graphics2D) g2.create();
    GlowPass pass = new GlowPass(editor, gg, frame, profile, clip, area, scale);
    try {
      gg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, profile.glowOpacity()));
      gg.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      gg.scale(1 / scale, 1 / scale);
      for (TextRuns.Run run : frame.runs()) pass.paintRun(run);
    } finally {
      gg.dispose();
    }
    if (pass.pending != null) atlas.repaintWhenReady(editor.getContentComponent(), pass.pending);
    stats.record(startNanos, pass.drawn);
  }

  private BufferedImage tinted(Editor editor, BufferedImage source, Color color) {
    int argb = color.getRGB();
    TintedMask key = new TintedMask(source, argb);
    BufferedImage cached = tintedMasks.get(key);
    if (cached != null) return cached;
    BufferedImage result =
        UIUtil.createImage(
            editor.getContentComponent(),
            source.getWidth(),
            source.getHeight(),
            BufferedImage.TYPE_INT_ARGB);
    int opacity = argb >>> 24;
    int rgb = argb & 0xFFFFFF;
    for (int y = 0; y < source.getHeight(); y++) {
      for (int x = 0; x < source.getWidth(); x++) {
        int sourceAlpha = source.getRGB(x, y) >>> 24;
        int alpha = (sourceAlpha * opacity + 127) / 255;
        result.setRGB(x, y, (alpha << 24) | rgb);
      }
    }
    if (tintedMasks.size() >= MAX_TINTED_MASKS) tintedMasks.clear();
    tintedMasks.put(key, result);
    return result;
  }

  private record TintedMask(BufferedImage source, int color) {}

  @RequiredArgsConstructor
  private final class GlowPass {
    private final Editor editor;
    private final Graphics2D graphics;
    private final TextRuns.Frame frame;
    private final RenderProfile profile;
    private final Rectangle clip;
    private final Rectangle area;
    private final double scale;
    private Rectangle pending;
    private int pendingRuns;
    private int drawn;

    void paintRun(TextRuns.Run run) {
      Color tint = null;
      if (profile.christmasPreset() != null) {
        tint =
            ChristmasGradientPresets.glowColor(
                run.color(), profile.christmasPreset(), profile.gradientActive());
        if (tint == null) return;
      }
      SemanticPalette palette = profile.palette();
      TokenSemantic base = palette == null ? null : palette.semanticForColor(run.color());
      GlyphVector glyphs = run.glyphs();
      int count = glyphs.getNumGlyphs();
      int[] codes = glyphs.getGlyphCodes(0, count, null);
      float[] positions = glyphs.getGlyphPositions(0, count + 1, null);
      float margin = run.font().getSize2D() * 2;
      boolean runPending = false;
      int radius = profile.glowRadius();
      for (int i = 0; i < count; ) {
        int from = i++;
        if (!inks(frame.text(), run, codes, from)) continue;
        TokenSemantic semantic = palette == null ? null : frame.semanticAt(run, from, base);
        while (i < count
            && i - from < MAX_WORD_GLYPHS
            && inks(frame.text(), run, codes, i)
            && (palette == null || frame.semanticAt(run, i, base) == semantic)) i++;
        double left = run.x() + positions[2 * from];
        double right = run.x() + positions[2 * i];
        if (left > area.getMaxX() + margin || right + margin < area.x) continue;
        if (palette != null) {
          tint = palette.glowColor(semantic, profile.gradientActive());
          if (tint == null) continue;
          radius = palette.glowRadius(semantic);
        }
        GlowMask mask = atlas.word(frame.text(), run, from, i, scale, radius);
        if (mask == GlowAtlas.PENDING) {
          runPending = true;
        } else if (mask != null) {
          double top = run.baseline() + positions[2 * from + 1];
          graphics.drawImage(
              tint == null ? mask.image() : tinted(editor, mask.image(), tint),
              (int) Math.round(left * scale) + mask.dx(),
              (int) Math.round(top * scale) + mask.dy(),
              null);
          drawn++;
        }
      }
      if (runPending && pending != clip) includePending(run);
    }

    private void includePending(TextRuns.Run run) {
      if (++pendingRuns > MAX_PENDING_RUN_BOUNDS
          || run.glyphs().getNumGlyphs() > MAX_PENDING_RUN_GLYPHS) {
        pending = clip;
        return;
      }
      Rectangle dirty = pendingBounds(run, clip, profile.glowPadding(), scale);
      if (!dirty.isEmpty()) pending = pending == null ? dirty : pending.union(dirty);
    }
  }
}
