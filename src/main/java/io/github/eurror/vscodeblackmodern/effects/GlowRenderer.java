package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.RangeHighlighter;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

final class GlowRenderer implements CustomHighlighterRenderer {
  private static final int INVISIBLE_GLYPH = 0xFFFF;
  private static final int MAX_WORD_GLYPHS = 32;
  private static final int MAX_PENDING_RUN_BOUNDS = 16;
  private static final int MAX_PENDING_RUN_GLYPHS = 256;

  private final EffectsSettings settings;
  private final GlowAtlas atlas;
  private final SharedFrame sharedFrame;
  private final PaintStats stats;
  private final Map<TintedMask, BufferedImage> tintedMasks = new LinkedHashMap<>(64, 0.75f, true);

  private record TintedMask(BufferedImage source, int color) {}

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
    boolean christmasNight = settings.christmasNightActive(editor);
    boolean rainyNoir = settings.rainyNoirActive(editor);
    boolean neonOverdrive = settings.neonOverdriveActive(editor);
    int radius =
        rainyNoir || neonOverdrive ? EffectsSettings.MAX_RADIUS : settings.glowRadius();
    int padding = GlowAtlas.padding(radius);
    Rectangle area =
        new Rectangle(
            clip.x - padding,
            clip.y - padding,
            clip.width + 2 * padding,
            clip.height + 2 * padding);
    FontRenderContext frc = TextRuns.editorContext(g2.getFontRenderContext());
    TextRuns.Frame frame =
        TextRuns.collect(editorEx, area, frc, rainyNoir || neonOverdrive);
    if (settings.gradientActive(editor)) sharedFrame.publish(editorEx, clip, frc, frame);
    double scale = g2.getTransform().getScaleX();
    if (frame.runs().isEmpty() || !(scale > 0)) return;

    Graphics2D gg = (Graphics2D) g2.create();
    int drawn = 0;
    Rectangle pending = null;
    int pendingRuns = 0;
    try {
      gg.setComposite(
          christmasNight || rainyNoir || neonOverdrive
              ? AlphaComposite.SrcOver
              : AlphaComposite.getInstance(AlphaComposite.SRC_OVER, settings.glowOpacity()));
      gg.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
      gg.scale(1 / scale, 1 / scale);
      for (TextRuns.Run run : frame.runs()) {
        Color glowColor = christmasNight ? christmasGlowColor(editor, run.color()) : null;
        if (christmasNight && glowColor == null) continue;
        GlyphVector glyphs = run.glyphs();
        int count = glyphs.getNumGlyphs();
        int[] codes = glyphs.getGlyphCodes(0, count, null);
        float[] positions = glyphs.getGlyphPositions(0, count + 1, null);
        float margin = run.font().getSize2D() * 2;
        boolean runPending = false;
        int i = 0;
        if (neonOverdrive) {
          while (i < count) {
            if (!inks(frame.text(), run, codes, i)) {
              i++;
              continue;
            }
            NeonOverdriveEffects.Semantic semantic = neonSemantic(frame, run, i);
            Color neonGlow =
                NeonOverdriveEffects.glowColor(semantic, settings.gradientActive(editor));
            int neonRadius = NeonOverdriveEffects.glowRadius(semantic);
            if (neonGlow == null || neonRadius <= 0) {
              i++;
              continue;
            }
            int from = i;
            while (i < count
                && i - from < MAX_WORD_GLYPHS
                && inks(frame.text(), run, codes, i)
                && neonSemantic(frame, run, i) == semantic) i++;
            double left = run.x() + positions[2 * from];
            double right = run.x() + positions[2 * i];
            if (left > area.getMaxX() + margin || right + margin < area.x) continue;
            GlowAtlas.Mask mask = atlas.word(frame.text(), run, from, i, scale, neonRadius);
            if (mask == GlowAtlas.PENDING) {
              runPending = true;
              continue;
            }
            if (mask == null) continue;
            double top = run.baseline() + positions[2 * from + 1];
            gg.drawImage(
                tinted(mask.image(), neonGlow),
                (int) Math.round(left * scale) + mask.dx(),
                (int) Math.round(top * scale) + mask.dy(),
                null);
            drawn++;
          }
          if (runPending && pending != clip) {
            if (++pendingRuns > MAX_PENDING_RUN_BOUNDS || count > MAX_PENDING_RUN_GLYPHS) {
              pending = clip;
              continue;
            }
            Rectangle dirty = pendingBounds(run, clip, padding, scale);
            if (!dirty.isEmpty()) pending = pending == null ? dirty : pending.union(dirty);
          }
          continue;
        }
        if (rainyNoir) {
          while (i < count) {
            if (!inks(frame.text(), run, codes, i)) {
              i++;
              continue;
            }
            RainyNoirEffects.Semantic semantic = rainySemantic(frame, run, i);
            Color rainyGlow = RainyNoirEffects.glowColor(semantic, settings.gradientActive(editor));
            int rainyRadius = RainyNoirEffects.glowRadius(semantic);
            if (rainyGlow == null || rainyRadius <= 0) {
              i++;
              continue;
            }
            int from = i;
            while (i < count
                && i - from < MAX_WORD_GLYPHS
                && inks(frame.text(), run, codes, i)
                && rainySemantic(frame, run, i) == semantic) i++;
            double left = run.x() + positions[2 * from];
            double right = run.x() + positions[2 * i];
            if (left > area.getMaxX() + margin || right + margin < area.x) continue;
            GlowAtlas.Mask mask = atlas.word(frame.text(), run, from, i, scale, rainyRadius);
            if (mask == GlowAtlas.PENDING) {
              runPending = true;
              continue;
            }
            if (mask == null) continue;
            double top = run.baseline() + positions[2 * from + 1];
            gg.drawImage(
                tinted(mask.image(), rainyGlow),
                (int) Math.round(left * scale) + mask.dx(),
                (int) Math.round(top * scale) + mask.dy(),
                null);
            drawn++;
          }
          if (runPending && pending != clip) {
            if (++pendingRuns > MAX_PENDING_RUN_BOUNDS || count > MAX_PENDING_RUN_GLYPHS) {
              pending = clip;
              continue;
            }
            Rectangle dirty = pendingBounds(run, clip, padding, scale);
            if (!dirty.isEmpty()) pending = pending == null ? dirty : pending.union(dirty);
          }
          continue;
        }
        while (i < count) {
          if (!inks(frame.text(), run, codes, i)) {
            i++;
            continue;
          }

          int from = i;
          while (i < count && i - from < MAX_WORD_GLYPHS && inks(frame.text(), run, codes, i)) i++;
          double left = run.x() + positions[2 * from];
          double right = run.x() + positions[2 * i];
          if (left > area.getMaxX() + margin || right + margin < area.x) continue;
          GlowAtlas.Mask mask = atlas.word(frame.text(), run, from, i, scale, radius);
          if (mask == GlowAtlas.PENDING) {
            runPending = true;
            continue;
          }
          if (mask == null) continue;
          double top = run.baseline() + positions[2 * from + 1];
          BufferedImage glow = christmasNight ? tinted(mask.image(), glowColor) : mask.image();
          gg.drawImage(
              glow,
              (int) Math.round(left * scale) + mask.dx(),
              (int) Math.round(top * scale) + mask.dy(),
              null);
          drawn++;
        }
        if (runPending && pending != clip) {
          if (++pendingRuns > MAX_PENDING_RUN_BOUNDS || count > MAX_PENDING_RUN_GLYPHS) {
            pending = clip;
            continue;
          }
          Rectangle dirty = pendingBounds(run, clip, padding, scale);
          if (!dirty.isEmpty()) pending = pending == null ? dirty : pending.union(dirty);
        }
      }
    } finally {
      gg.dispose();
    }
    if (pending != null) atlas.repaintWhenReady(editor.getContentComponent(), pending);
    stats.record(startNanos, drawn);
  }

  private static RainyNoirEffects.Semantic rainySemantic(
      TextRuns.Frame frame, TextRuns.Run run, int glyphIndex) {
    int offset = run.start() + run.glyphs().getGlyphCharIndex(glyphIndex);
    if (frame.isDiagnosticError(offset)) return RainyNoirEffects.Semantic.ERROR;
    if (frame.isDiagnosticWarning(offset)) return null;
    return RainyNoirEffects.semanticForColor(run.color());
  }

  private static NeonOverdriveEffects.Semantic neonSemantic(
      TextRuns.Frame frame, TextRuns.Run run, int glyphIndex) {
    int offset = run.start() + run.glyphs().getGlyphCharIndex(glyphIndex);
    if (frame.isDiagnosticError(offset)) return NeonOverdriveEffects.Semantic.ERROR;
    if (frame.isDiagnosticWarning(offset)) return NeonOverdriveEffects.Semantic.WARNING;
    return NeonOverdriveEffects.semanticForColor(run.color());
  }

  private Color christmasGlowColor(Editor editor, Color syntaxColor) {
    Color glow = ChristmasGradientPresets.glowColor(syntaxColor);
    if (glow == null || !settings.gradientActive(editor)) return glow;
    List<Color> stops = ChristmasGradientPresets.stopsFor(settings.gradientPreset(), syntaxColor);
    if (stops == null) return glow;
    Color first = stops.getFirst();
    return new Color(first.getRed(), first.getGreen(), first.getBlue(), glow.getAlpha());
  }

  private BufferedImage tinted(BufferedImage source, Color color) {
    TintedMask key = new TintedMask(source, color.getRGB());
    BufferedImage cached = tintedMasks.get(key);
    if (cached != null) return cached;
    BufferedImage result =
        new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < source.getHeight(); y++) {
      for (int x = 0; x < source.getWidth(); x++) {
        int sourceAlpha = source.getRGB(x, y) >>> 24;
        int alpha = (sourceAlpha * color.getAlpha() + 127) / 255;
        result.setRGB(x, y, (alpha << 24) | (color.getRGB() & 0xFFFFFF));
      }
    }
    if (tintedMasks.size() >= 256) tintedMasks.clear();
    tintedMasks.put(key, result);
    return result;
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
}
