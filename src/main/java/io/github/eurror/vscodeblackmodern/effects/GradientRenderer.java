package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.CustomHighlighterOrder;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import io.github.eurror.vscodeblackmodern.effects.palette.PaletteColors;
import io.github.eurror.vscodeblackmodern.effects.palette.SemanticPalette;
import io.github.eurror.vscodeblackmodern.effects.palette.TokenSemantic;
import io.github.eurror.vscodeblackmodern.settings.ChristmasGradientPresets;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class GradientRenderer implements CustomHighlighterRenderer {
  private static final float MIN_SATURATION = 0.08f;
  private static final int CLIP_GLYPH_THRESHOLD = 256;
  private static final int MAX_SINGLE_GLYPHS = 4096;
  private final EffectsSettings settings;
  private final SharedFrame sharedFrame;
  private final PaintStats stats = new PaintStats("gradient", null);
  private final Map<SingleGlyph, GlyphVector> singleGlyphs = new HashMap<>();

  private static boolean outsideHorizontalClip(TextRuns.Run run, Rectangle clip) {
    GlyphVector glyphs = run.glyphs();
    double margin = run.font().getSize2D() * 2;
    double end = run.x() + run.advance();
    if (run.x() <= clip.getMaxX() + margin && end >= clip.x - margin) return false;
    Rectangle2D bounds = glyphs.getVisualBounds();
    return run.x() + bounds.getMaxX() < clip.x - 2
        || run.x() + bounds.getMinX() > clip.getMaxX() + 2;
  }

  private static Color shiftHue(Color color, int degrees) {
    float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
    if (hsb[1] < MIN_SATURATION) return color;
    float hue = hsb[0] + degrees / 360f;
    hue -= (float) Math.floor(hue);
    return PaletteColors.rgba(Color.HSBtoRGB(hue, hsb[1], hsb[2]), color.getAlpha());
  }

  private static int wordsOf(TextRuns.Frame frame, TextRuns.Run run, int[] wordOfChar) {
    CharSequence text = frame.text();
    int word = -1;
    boolean inWord = false;
    boolean previousError = false;
    for (int offset = run.start(); offset < run.end(); offset++) {
      if (Character.isWhitespace(text.charAt(offset))) {
        wordOfChar[offset - run.start()] = -1;
        inWord = false;
        continue;
      }
      boolean isError = frame.isDiagnosticError(offset);
      if (!inWord || frame.isTokenStart(offset) || isError != previousError) word++;
      inWord = true;
      previousError = isError;
      wordOfChar[offset - run.start()] = word;
    }
    return word + 1;
  }

  private static int mix(List<Color> stops, float t) {
    float position = t * (stops.size() - 1);
    int fromIndex = Math.min((int) position, stops.size() - 1);
    int toIndex = Math.min(fromIndex + 1, stops.size() - 1);
    float progress = position - fromIndex;
    int from = stops.get(fromIndex).getRGB();
    int to = stops.get(toIndex).getRGB();
    return channel(from >>> 16, to >>> 16, progress) << 16
        | channel(from >>> 8, to >>> 8, progress) << 8
        | channel(from, to, progress);
  }

  private static int channel(int from, int to, float t) {
    int start = from & 255;
    return Math.round(start + ((to & 255) - start) * t);
  }

  private static List<Color> gradientStops(RenderProfile profile, Color color) {
    if (profile.christmasPreset() != null)
      return ChristmasGradientPresets.stopsFor(profile.christmasPreset(), color);
    Color target = shiftHue(color, profile.hueShift());
    return target.getRGB() == color.getRGB() ? null : List.of(color, target);
  }

  // Gradients must run after the editor draws the text; isForeground() is marked for removal.
  @SuppressWarnings("UnstableApiUsage")
  @Override
  public @NotNull CustomHighlighterOrder getOrder() {
    return CustomHighlighterOrder.AFTER_TEXT;
  }

  @Override
  public void paint(
      @NotNull Editor editor, @NotNull RangeHighlighter highlighter, @NotNull Graphics g) {
    if (!(editor instanceof EditorEx editorEx) || !(g instanceof Graphics2D g2)) return;
    RenderProfile profile = RenderProfile.forEditor(editor, settings);
    if (!profile.gradientActive()) return;
    Rectangle clip = g2.getClipBounds();
    if (clip == null) return;
    long startNanos = System.nanoTime();
    FontRenderContext frc = TextRuns.editorContext(g2.getFontRenderContext());
    TextRuns.Frame frame = sharedFrame.take(editorEx, clip, frc);
    if (frame == null || frame == TextRuns.Frame.EMPTY)
      frame = TextRuns.collect(editorEx, clip, frc, profile.palette() != null);
    if (frame.runs().isEmpty()) return;
    int ascent = editor.getAscent();
    int lineHeight = editor.getLineHeight();
    Graphics2D gg = (Graphics2D) g2.create();
    WordBounds words = new WordBounds();
    int glyphCount = 0;
    try {
      for (TextRuns.Run run : frame.runs()) {
        double top = run.baseline() - ascent;
        if (!run.exact() || top > clip.getMaxY() || top + lineHeight < clip.y) continue;
        if (outsideHorizontalClip(run, clip)) continue;
        glyphCount += paintRun(frame, run, profile, gg, clip, words);
      }
    } finally {
      gg.dispose();
    }
    stats.record(startNanos, glyphCount);
  }

  private int paintRun(
      TextRuns.Frame frame,
      TextRuns.Run run,
      RenderProfile profile,
      Graphics2D g,
      Rectangle clip,
      WordBounds words) {
    SemanticPalette palette = profile.palette();
    TokenSemantic base = palette == null ? null : palette.semanticForColor(run.color());
    List<Color> stops = palette == null ? gradientStops(profile, run.color()) : null;
    if (palette == null && stops == null) return 0;
    GlyphVector glyphs = run.glyphs();
    int glyphCount = glyphs.getNumGlyphs();
    float[] positions = run.positions();

    FontRenderContext frc = g.getFontRenderContext();
    boolean clipGlyphs = false;
    double margin = 0;
    if (glyphCount > CLIP_GLYPH_THRESHOLD) {
      AffineTransform transform = g.getTransform();
      double scale = Math.abs(transform.getScaleX());
      clipGlyphs =
          scale > 0
              && Double.isFinite(scale)
              && transform.getShearX() == 0
              && transform.getShearY() == 0;
      if (clipGlyphs) margin = 2 / Math.min(scale, 1);
    }
    if (!words.prepare(frame, run, clip, margin)) return 0;
    int original = run.color().getRGB();
    int previousRgb = -1;
    int painted = 0;
    for (int i = words.firstGlyph; i < words.limit; i++) {
      int word = words.clipped ? 0 : words.index[glyphs.getGlyphCharIndex(i)];
      if (word < 0) continue;
      double width = words.end[word] - words.start[word];
      if (width < 1) continue;
      if (clipGlyphs && !words.clipped && glyphs.getGlyphTransform(i) == null) {
        Rectangle2D bounds = glyphs.getGlyphVisualBounds(i).getBounds2D();
        if (run.x() + bounds.getMaxX() < clip.x - margin
            || run.x() + bounds.getMinX() > clip.getMaxX() + margin) continue;
      }
      float progress = (float) Math.clamp((positions[2 * i] - words.start[word]) / width, 0, 1);
      List<Color> glyphStops =
          palette == null ? stops : palette.stopsFor(frame.semanticAt(run, i, base));
      if (glyphStops == null) continue;
      int rgb = mix(glyphStops, progress);
      if (rgb == (original & 0xFFFFFF)) continue;
      if (rgb != previousRgb) {
        g.setColor(PaletteColors.rgba(rgb, original >>> 24));
        previousRgb = rgb;
      }
      GlyphVector single = singleGlyph(frame, run, i, frc);
      g.drawGlyphVector(single, run.x() + positions[2 * i], run.baseline() + positions[2 * i + 1]);
      painted++;
    }

    return painted;
  }

  private GlyphVector singleGlyph(
      TextRuns.Frame frame, TextRuns.Run run, int index, FontRenderContext frc) {
    SingleGlyph key = new SingleGlyph(run.font(), run.glyphs().getGlyphCode(index), frc);
    GlyphVector cached = singleGlyphs.get(key);
    if (cached != null) return cached;
    if (singleGlyphs.size() >= MAX_SINGLE_GLYPHS) singleGlyphs.clear();
    GlyphVector created = run.singleGlyph(frame.text(), index, frc);
    singleGlyphs.put(key, created);
    return created;
  }

  private record SingleGlyph(Font font, int code, FontRenderContext frc) {}

  private static final class WordBounds {
    private int[] index = new int[64];
    private double[] start = new double[8];
    private double[] end = new double[8];
    private int firstGlyph;
    private int limit;
    private boolean clipped;

    boolean prepare(TextRuns.Frame frame, TextRuns.Run run, Rectangle clip, double margin) {
      GlyphVector glyphs = run.glyphs();
      firstGlyph = 0;
      limit = glyphs.getNumGlyphs();
      clipped = margin > 0 && frame.isSingleWord(run) && clipSingleWord(run, clip, margin);
      if (clipped) return firstGlyph < limit;
      int length = run.end() - run.start();
      if (index.length < length) index = new int[Math.max(length, index.length * 2)];
      int count = wordsOf(frame, run, index);
      if (count == 0) return false;
      if (start.length < count) {
        start = new double[Math.max(count, start.length * 2)];
        end = new double[start.length];
      }
      Arrays.fill(start, 0, count, Double.POSITIVE_INFINITY);
      Arrays.fill(end, 0, count, Double.NEGATIVE_INFINITY);
      float[] positions = run.positions();
      for (int i = 0; i < glyphs.getNumGlyphs(); i++) {
        int word = index[glyphs.getGlyphCharIndex(i)];
        if (word < 0) continue;
        start[word] = Math.min(start[word], positions[2 * i]);
        end[word] = Math.max(end[word], positions[2 * i + 2]);
      }
      return true;
    }

    private boolean clipSingleWord(TextRuns.Run run, Rectangle clip, double margin) {
      GlyphVector glyphs = run.glyphs();
      if ((glyphs.getLayoutFlags()
              & (GlyphVector.FLAG_HAS_TRANSFORMS
                  | GlyphVector.FLAG_COMPLEX_GLYPHS
                  | GlyphVector.FLAG_RUN_RTL))
          != 0) return false;
      float[] positions = run.positions();
      // Measure each distinct glyph's ink relative to its origin, including overhangs.
      int[] seen = new int[128];
      double left = 0;
      double right = 0;
      for (int i = 0; i < limit; i++) {
        float x = positions[2 * i];
        if (!(x <= positions[2 * i + 2])) return false;
        int code = glyphs.getGlyphCode(i);
        int slot = code & (seen.length - 1);
        if (code != 0 && seen[slot] == code) continue;
        seen[slot] = code;
        Rectangle2D bounds = glyphs.getGlyphVisualBounds(i).getBounds2D();
        left = Math.min(left, bounds.getMinX() - x);
        right = Math.max(right, bounds.getMaxX() - x);
      }
      start[0] = positions[0];
      end[0] = run.advance();
      firstGlyph = lowerBound(positions, clip.getMinX() - run.x() - right - margin);
      limit = lowerBound(positions, clip.getMaxX() - run.x() - left + margin + 1);
      return true;
    }

    private static int lowerBound(float[] positions, double x) {
      int low = 0;
      int high = positions.length / 2 - 1;
      while (low < high) {
        int mid = (low + high) >>> 1;
        if (positions[mid * 2] < x) low = mid + 1;
        else high = mid;
      }
      return low;
    }
  }
}
