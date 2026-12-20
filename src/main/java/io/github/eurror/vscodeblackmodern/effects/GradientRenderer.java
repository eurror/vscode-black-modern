package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.CustomHighlighterOrder;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.RangeHighlighter;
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
import org.jetbrains.annotations.NotNull;

final class GradientRenderer implements CustomHighlighterRenderer {
  private static final float MIN_SATURATION = 0.08f;
  private static final int CLIP_GLYPH_THRESHOLD = 256;
  private static final int MAX_SINGLE_GLYPHS = 4096;

  private record SingleGlyph(Font font, int code, FontRenderContext frc) {}

  private final EffectsSettings settings;
  private final SharedFrame sharedFrame;
  private final PaintStats stats = new PaintStats("gradient", null);
  private final Map<SingleGlyph, GlyphVector> singleGlyphs = new HashMap<>();

  GradientRenderer(EffectsSettings settings, SharedFrame sharedFrame) {
    this.settings = settings;
    this.sharedFrame = sharedFrame;
  }

  @Override
  public @NotNull CustomHighlighterOrder getOrder() {
    return CustomHighlighterOrder.AFTER_TEXT;
  }

  @Override
  public void paint(
      @NotNull Editor editor, @NotNull RangeHighlighter highlighter, @NotNull Graphics g) {
    if (!(editor instanceof EditorEx editorEx)
        || !(g instanceof Graphics2D g2)
        || !settings.gradientActive(editor)) return;
    Rectangle clip = g2.getClipBounds();
    if (clip == null) return;
    long startNanos = System.nanoTime();
    FontRenderContext frc = TextRuns.editorContext(g2.getFontRenderContext());
    boolean rainyNoir = settings.rainyNoirActive(editor);
    boolean neonOverdrive = settings.neonOverdriveActive(editor);
    TextRuns.Frame frame = sharedFrame.take(editorEx, clip, frc);
    if (frame == null || frame == TextRuns.Frame.EMPTY)
      frame = TextRuns.collect(editorEx, clip, frc, rainyNoir || neonOverdrive);
    if (frame.runs().isEmpty()) return;
    int hueShift = settings.gradientHueShift();
    boolean christmasNight = settings.christmasNightActive(editor);
    int ascent = editor.getAscent();
    int lineHeight = editor.getLineHeight();
    Graphics2D gg = (Graphics2D) g2.create();
    int glyphCount = 0;
    try {
      for (TextRuns.Run run : frame.runs()) {
        double top = run.baseline() - ascent;
        if (!run.exact() || top > clip.getMaxY() || top + lineHeight < clip.y) continue;
        if (outsideHorizontalClip(run, clip)) continue;
        List<Color> stops;
        if (christmasNight) {
          stops = ChristmasGradientPresets.stopsFor(settings.gradientPreset(), run.color());
          if (stops == null) continue;
        } else if (neonOverdrive) {
          stops = List.of();
        } else if (rainyNoir) {
          stops = List.of();
        } else {
          Color target = shiftHue(run.color(), hueShift);
          if (target.getRGB() == run.color().getRGB()) continue;
          stops = List.of(run.color(), target);
        }
        glyphCount +=
            paintRun(frame, run, stops, gg, clip, rainyNoir, neonOverdrive);
      }
    } finally {
      gg.dispose();
    }
    stats.record(startNanos, glyphCount);
  }

  private static boolean outsideHorizontalClip(TextRuns.Run run, Rectangle clip) {
    GlyphVector glyphs = run.glyphs();
    double margin = run.font().getSize2D() * 2;
    double end = run.x() + glyphs.getGlyphPosition(glyphs.getNumGlyphs()).getX();
    if (run.x() <= clip.getMaxX() + margin && end >= clip.x - margin) return false;
    Rectangle2D bounds = glyphs.getVisualBounds();
    return run.x() + bounds.getMaxX() < clip.x - 2
        || run.x() + bounds.getMinX() > clip.getMaxX() + 2;
  }

  static Color shiftHue(Color color, int degrees) {
    float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
    if (hsb[1] < MIN_SATURATION) return color;
    float hue = hsb[0] + degrees / 360f;
    hue -= (float) Math.floor(hue);
    return new Color(Color.HSBtoRGB(hue, hsb[1], hsb[2]) & 0xFFFFFF | color.getAlpha() << 24, true);
  }

  private int paintRun(
      TextRuns.Frame frame,
      TextRuns.Run run,
      List<Color> stops,
      Graphics2D g,
      Rectangle clip,
      boolean rainyNoir,
      boolean neonOverdrive) {
    int[] wordOfChar = wordsOf(frame, run, rainyNoir || neonOverdrive);
    int wordCount = 0;
    for (int word : wordOfChar) wordCount = Math.max(wordCount, word + 1);
    if (wordCount == 0) return 0;

    GlyphVector glyphs = run.glyphs();
    int glyphCount = glyphs.getNumGlyphs();
    float[] positions = glyphs.getGlyphPositions(0, glyphCount + 1, null);
    double[] wordStart = new double[wordCount];
    double[] wordEnd = new double[wordCount];
    Arrays.fill(wordStart, Double.POSITIVE_INFINITY);
    Arrays.fill(wordEnd, Double.NEGATIVE_INFINITY);
    for (int i = 0; i < glyphCount; i++) {
      int word = wordOfChar[glyphs.getGlyphCharIndex(i)];
      if (word < 0) continue;
      wordStart[word] = Math.min(wordStart[word], positions[2 * i]);
      wordEnd[word] = Math.max(wordEnd[word], positions[2 * i + 2]);
    }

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
      int word = wordOfChar[glyphs.getGlyphCharIndex(i)];
      if (word < 0) continue;
      double width = wordEnd[word] - wordStart[word];
      if (width < 1) continue;
      if (clipGlyphs && glyphs.getGlyphTransform(i) == null) {
        Rectangle2D bounds = glyphs.getGlyphVisualBounds(i).getBounds2D();
        if (run.x() + bounds.getMaxX() < clip.x - margin
            || run.x() + bounds.getMinX() > clip.getMaxX() + margin) continue;
      }
      float progress = (float) Math.clamp((positions[2 * i] - wordStart[word]) / width, 0, 1);
      List<Color> glyphStops =
          neonOverdrive
              ? neonStops(frame, run, i)
              : rainyNoir ? rainyStops(frame, run, i) : stops;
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

  private static List<Color> rainyStops(TextRuns.Frame frame, TextRuns.Run run, int glyphIndex) {
    int offset = run.start() + run.glyphs().getGlyphCharIndex(glyphIndex);
    if (frame.isDiagnosticError(offset))
      return RainyNoirEffects.stopsFor(RainyNoirEffects.Semantic.ERROR);
    if (frame.isDiagnosticWarning(offset)) return null;
    RainyNoirEffects.Semantic semantic = RainyNoirEffects.semanticForColor(run.color());
    return semantic == null ? null : RainyNoirEffects.stopsFor(semantic);
  }

  private static List<Color> neonStops(TextRuns.Frame frame, TextRuns.Run run, int glyphIndex) {
    int offset = run.start() + run.glyphs().getGlyphCharIndex(glyphIndex);
    if (frame.isDiagnosticError(offset))
      return NeonOverdriveEffects.stopsFor(NeonOverdriveEffects.Semantic.ERROR);
    if (frame.isDiagnosticWarning(offset)) return null;
    NeonOverdriveEffects.Semantic semantic =
        NeonOverdriveEffects.semanticForColor(run.color());
    return semantic == null ? null : NeonOverdriveEffects.stopsFor(semantic);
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

  private static int[] wordsOf(
      TextRuns.Frame frame, TextRuns.Run run, boolean diagnosticBoundaries) {
    CharSequence text = frame.text();
    int[] wordOfChar = new int[run.end() - run.start()];
    int word = -1;
    boolean inWord = false;
    boolean previousError = false;
    for (int offset = run.start(); offset < run.end(); offset++) {
      if (Character.isWhitespace(text.charAt(offset))) {
        wordOfChar[offset - run.start()] = -1;
        inWord = false;
        continue;
      }
      boolean isError = diagnosticBoundaries && frame.isDiagnosticError(offset);
      if (!inWord
          || frame.isTokenStart(offset)
          || (diagnosticBoundaries && isError != previousError)) word++;
      inWord = true;
      previousError = isError;
      wordOfChar[offset - run.start()] = word;
    }
    return wordOfChar;
  }

  private static Color mix(List<Color> stops, float t, int alpha) {
    float position = t * (stops.size() - 1);
    int fromIndex = Math.min((int) position, stops.size() - 1);
    int toIndex = Math.min(fromIndex + 1, stops.size() - 1);
    float progress = position - fromIndex;
    Color from = stops.get(fromIndex);
    Color to = stops.get(toIndex);
    return new Color(
        Math.round(from.getRed() + (to.getRed() - from.getRed()) * progress),
        Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * progress),
        Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * progress),
        alpha);
  }
}
