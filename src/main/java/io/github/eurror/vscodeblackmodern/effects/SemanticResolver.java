package io.github.eurror.vscodeblackmodern.effects;

import io.github.eurror.vscodeblackmodern.effects.palette.NeonOverdriveEffects;
import io.github.eurror.vscodeblackmodern.effects.palette.RainyNoirEffects;
import io.github.eurror.vscodeblackmodern.effects.palette.TokenSemantic;

final class SemanticResolver {
  private SemanticResolver() {}

  static TokenSemantic at(
      TextRuns.Frame frame, TextRuns.Run run, int glyphIndex, boolean neonOverdrive) {
    int offset = run.start() + run.glyphs().getGlyphCharIndex(glyphIndex);
    if (frame.isDiagnosticError(offset)) return TokenSemantic.ERROR;
    if (frame.isDiagnosticWarning(offset)) return neonOverdrive ? TokenSemantic.WARNING : null;
    return neonOverdrive
        ? NeonOverdriveEffects.semanticForColor(run.color())
        : RainyNoirEffects.semanticForColor(run.color());
  }
}
