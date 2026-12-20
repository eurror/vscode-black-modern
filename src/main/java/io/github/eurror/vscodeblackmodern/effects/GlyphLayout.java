package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.colors.FontPreferences;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.impl.ComplementaryFontsRegistry;
import com.intellij.util.ui.JdkConstants;
import io.github.eurror.vscodeblackmodern.effects.TextRuns.Run;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Point2D;
import java.text.Bidi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class GlyphLayout {
  private static final int ASCII_CACHE_SIZE = 128;
  private static final double ALIGNMENT_TOLERANCE = 0.5;
  private final EditorEx editor;
  private final CharSequence text;
  private final FontRenderContext frc;
  private final FontPreferences fontPreferences;
  private final Rectangle area;
  private final Font[][] asciiFonts = new Font[4][];
  private final Map<Integer, Font> otherFonts = new HashMap<>();
  private final List<Piece> segment = new ArrayList<>();
  private final List<Run> runs = new ArrayList<>();

  GlyphLayout(EditorEx editor, CharSequence text, FontRenderContext frc, Rectangle area) {
    this.editor = editor;
    this.text = text;
    this.frc = frc;
    this.area = area;
    fontPreferences = editor.getColorsScheme().getFontPreferences();
  }

  private static double advance(GlyphVector glyphs) {
    return glyphs.getGlyphPosition(glyphs.getNumGlyphs()).getX();
  }

  private static boolean hasSurrogates(char[] chars) {
    for (char c : chars) {
      if (Character.isSurrogate(c)) return true;
    }
    return false;
  }

  List<Run> runs() {
    return runs;
  }

  void append(int from, int to, Font font, Color color, boolean layoutBreak) {
    if (layoutBreak || (!segment.isEmpty() && segment.getLast().to() != from)) flush();
    segment.add(new Piece(from, to, font, color));
  }

  void flush() {
    if (segment.isEmpty()) return;
    try {
      Point2D origin = editor.offsetToPoint2D(segment.getFirst().from(), true, false);
      double top = origin.getY();
      if (top > area.getMaxY() || top + editor.getLineHeight() < area.y) return;
      float baseline = (float) (top + editor.getAscent());
      layoutSegment(origin.getX(), baseline);
    } finally {
      segment.clear();
    }
  }

  private void layoutSegment(double x, float baseline) {
    GlyphVector[] shaped = new GlyphVector[segment.size()];
    double end = x;
    boolean complete = true;
    for (int i = 0; i < segment.size(); i++) {
      GlyphVector glyphs = shape(segment.get(i));
      shaped[i] = glyphs;
      if (glyphs == null) complete = false;
      else end += advance(glyphs);
    }
    double expectedEnd = editor.offsetToPoint2D(segment.getLast().to(), false, true).getX();
    // Fall back to editor coordinates when shaping disagrees with the editor's layout.
    boolean aligned = complete && Math.abs(expectedEnd - end) < ALIGNMENT_TOLERANCE;
    for (int i = 0; i < segment.size(); i++) {
      Piece piece = segment.get(i);
      GlyphVector glyphs = shaped[i];
      if (glyphs == null) continue;
      if (notBlank(piece.from(), piece.to())) {
        Run run =
            aligned
                ? piece.run((float) x, baseline, glyphs, true)
                : layoutAlone(piece, baseline, glyphs);
        if (run != null) runs.add(run);
      }
      if (aligned) x += advance(glyphs);
    }
  }

  private Run layoutAlone(Piece piece, float baseline, GlyphVector glyphs) {
    float x = (float) editor.offsetToPoint2D(piece.from(), true, false).getX();
    double expectedWidth = editor.offsetToPoint2D(piece.to(), false, true).getX() - x;
    boolean exact = Math.abs(expectedWidth - advance(glyphs)) < ALIGNMENT_TOLERANCE;
    if (!exact) {
      if (glyphs.getNumGlyphs() != piece.to() - piece.from()) return null;
      for (int i = 0; i < glyphs.getNumGlyphs(); i++) {
        double charX = editor.offsetToPoint2D(piece.from() + i, true, false).getX() - x;
        glyphs.setGlyphPosition(i, new Point2D.Double(charX, 0));
      }
    }
    return piece.run(x, baseline, glyphs, exact);
  }

  private GlyphVector shape(Piece piece) {
    char[] chars = new char[piece.to() - piece.from()];
    for (int i = 0; i < chars.length; i++) chars[i] = text.charAt(piece.from() + i);
    Font font = piece.font();
    boolean complex =
        font.hasLayoutAttributes()
            || Font.textRequiresLayout(chars, 0, chars.length)
            || hasSurrogates(chars);
    if (complex && Bidi.requiresBidi(chars, 0, chars.length)) return null;
    return complex
        ? font.layoutGlyphVector(frc, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT)
        : font.createGlyphVector(frc, chars);
  }

  private boolean notBlank(int from, int to) {
    for (int i = from; i < to; i++) {
      if (!Character.isWhitespace(text.charAt(i))) return true;
    }
    return false;
  }

  Font fontFor(int codePoint, int style) {
    @JdkConstants.FontStyle
    int styleIndex =
        ((style & Font.BOLD) != 0 ? Font.BOLD : Font.PLAIN)
            | ((style & Font.ITALIC) != 0 ? Font.ITALIC : Font.PLAIN);
    if (codePoint < ASCII_CACHE_SIZE) {
      Font[] cache = asciiFonts[styleIndex];
      if (cache == null) cache = asciiFonts[styleIndex] = new Font[ASCII_CACHE_SIZE];
      Font font = cache[codePoint];
      if (font == null) font = cache[codePoint] = lookupFont(codePoint, styleIndex);
      return font;
    }
    Integer key = codePoint << 2 | styleIndex;
    Font font = otherFonts.get(key);
    if (font == null) {
      font = lookupFont(codePoint, styleIndex);
      otherFonts.put(key, font);
    }
    return font;
  }

  private Font lookupFont(int codePoint, @JdkConstants.FontStyle int styleIndex) {
    return ComplementaryFontsRegistry.getFontAbleToDisplay(
            codePoint, styleIndex, fontPreferences, frc)
        .getFont();
  }

  private record Piece(int from, int to, Font font, Color color) {
    Run run(float x, float baseline, GlyphVector glyphs, boolean exact) {
      return new Run(
          from,
          to,
          font,
          color,
          x,
          baseline,
          glyphs,
          exact,
          glyphs.getGlyphPositions(0, glyphs.getNumGlyphs() + 1, null));
    }
  }
}
