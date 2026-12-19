package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.CustomHighlighterOrder;
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.util.Arrays;
import org.jetbrains.annotations.NotNull;

final class GradientRenderer implements CustomHighlighterRenderer {
  private static final float MIN_SATURATION = 0.08f;

  private final EffectsSettings settings;
  private final SharedFrame sharedFrame;
  private final PaintStats stats = new PaintStats("gradient", null);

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
    FontRenderContext frc = g2.getFontRenderContext();
    TextRuns.Frame frame = sharedFrame.take(editorEx, clip, frc);
    if (frame == null || frame == TextRuns.Frame.EMPTY)
      frame = TextRuns.collect(editorEx, clip, frc);
    if (frame.runs().isEmpty()) return;
    int hueShift = settings.gradientHueShift();
    int ascent = editor.getAscent();
    int lineHeight = editor.getLineHeight();
    Graphics2D gg = (Graphics2D) g2.create();
    int glyphCount = 0;
    try {
      for (TextRuns.Run run : frame.runs()) {
        double top = run.baseline() - ascent;
        if (!run.exact() || top > clip.getMaxY() || top + lineHeight < clip.y) continue;
        Color target = shiftHue(run.color(), hueShift);
        if (target.getRGB() == run.color().getRGB()) continue;
        glyphCount += paintRun(frame, run, target, gg);
      }
    } finally {
      gg.dispose();
    }
    stats.record(startNanos, glyphCount);
  }

  static Color shiftHue(Color color, int degrees) {
    float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
    if (hsb[1] < MIN_SATURATION) return color;
    float hue = hsb[0] + degrees / 360f;
    hue -= (float) Math.floor(hue);
    return new Color(Color.HSBtoRGB(hue, hsb[1], hsb[2]) & 0xFFFFFF | color.getAlpha() << 24, true);
  }

  private static int paintRun(TextRuns.Frame frame, TextRuns.Run run, Color target, Graphics2D g) {
    int[] wordOfChar = wordsOf(frame, run);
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
    int painted = 0;
    for (int i = 0; i < glyphCount; i++) {
      int word = wordOfChar[glyphs.getGlyphCharIndex(i)];
      if (word < 0) continue;
      double width = wordEnd[word] - wordStart[word];
      if (width < 1) continue;
      float progress = (float) Math.clamp((positions[2 * i] - wordStart[word]) / width, 0, 1);
      Color color = mix(run.color(), target, progress);
      if (color.getRGB() == run.color().getRGB()) continue;
      g.setColor(color);
      GlyphVector single = singleGlyph(frame.text(), run, i, frc);
      g.drawGlyphVector(single, run.x() + positions[2 * i], run.baseline() + positions[2 * i + 1]);
      painted++;
    }
    return painted;
  }

  private static GlyphVector singleGlyph(
      CharSequence text, TextRuns.Run run, int index, FontRenderContext frc) {
    GlyphVector glyphs = run.glyphs();
    int code = glyphs.getGlyphCode(index);
    int from = run.start() + glyphs.getGlyphCharIndex(index);
    int to =
        index + 1 < glyphs.getNumGlyphs()
            ? run.start() + glyphs.getGlyphCharIndex(index + 1)
            : run.end();
    if (from < to) {
      GlyphVector fromChars =
          run.font().createGlyphVector(frc, text.subSequence(from, to).toString());
      if (fromChars.getNumGlyphs() == 1 && fromChars.getGlyphCode(0) == code) return fromChars;
    }
    return run.font().createGlyphVector(frc, new int[] {code});
  }

  private static int[] wordsOf(TextRuns.Frame frame, TextRuns.Run run) {
    CharSequence text = frame.text();
    int[] wordOfChar = new int[run.end() - run.start()];
    int word = -1;
    boolean inWord = false;
    for (int offset = run.start(); offset < run.end(); offset++) {
      if (Character.isWhitespace(text.charAt(offset))) {
        wordOfChar[offset - run.start()] = -1;
        inWord = false;
        continue;
      }
      if (!inWord || frame.isTokenStart(offset)) word++;
      inWord = true;
      wordOfChar[offset - run.start()] = word;
    }
    return wordOfChar;
  }

  private static Color mix(Color from, Color to, float t) {
    return new Color(
        Math.round(from.getRed() + (to.getRed() - from.getRed()) * t),
        Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * t),
        Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * t),
        from.getAlpha());
  }
}
