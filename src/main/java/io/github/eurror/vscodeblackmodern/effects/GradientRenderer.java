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

  private static Color mix(List<Color> stops, float t, int alpha) {
    float position = t * (stops.size() - 1);
    int fromIndex = Math.min((int) position, stops.size() - 1);
    int toIndex = Math.min(fromIndex + 1, stops.size() - 1);
    float progress = position - fromIndex;
    Color from = stops.get(fromIndex);
    Color to = stops.get(toIndex);
    int red = Math.round(from.getRed() + (to.getRed() - from.getRed()) * progress);
    int green = Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * progress);
    int blue = Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * progress);
    return PaletteColors.rgba(red << 16 | green << 8 | blue, alpha);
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
    if (!words.prepare(frame, run)) return 0;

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
    int painted = 0;
    for (int i = 0; i < glyphCount; i++) {
      int word = words.index[glyphs.getGlyphCharIndex(i)];
      if (word < 0) continue;
      double width = words.end[word] - words.start[word];
      if (width < 1) continue;
      if (clipGlyphs && glyphs.getGlyphTransform(i) == null) {
        Rectangle2D bounds = glyphs.getGlyphVisualBounds(i).getBounds2D();
        if (run.x() + bounds.getMaxX() < clip.x - margin
            || run.x() + bounds.getMinX() > clip.getMaxX() + margin) continue;
      }
      float progress = (float) Math.clamp((positions[2 * i] - words.start[word]) / width, 0, 1);
      List<Color> glyphStops =
          palette == null ? stops : palette.stopsFor(frame.semanticAt(run, i, base));
      if (glyphStops == null) continue;
      Color color = mix(glyphStops, progress, run.color().getAlpha());
      if (color.getRGB() == run.color().getRGB()) continue;
      g.setColor(color);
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

    boolean prepare(TextRuns.Frame frame, TextRuns.Run run) {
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
      GlyphVector glyphs = run.glyphs();
      float[] positions = run.positions();
      for (int i = 0; i < glyphs.getNumGlyphs(); i++) {
        int word = index[glyphs.getGlyphCharIndex(i)];
        if (word < 0) continue;
        start[word] = Math.min(start[word], positions[2 * i]);
        end[word] = Math.max(end[word], positions[2 * i + 2]);
      }
      return true;
    }
  }
}
