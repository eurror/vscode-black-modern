package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.diagnostic.Logger;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class PaintStats {
  private static final Logger LOG = Logger.getInstance(PaintStats.class);
  private static final boolean ENABLED = Boolean.getBoolean("vscode.cyberpunk.effects.debug");
  private static final long REPORT_INTERVAL_NANOS = 10_000_000_000L;

  private final String name;
  private final @Nullable GlowAtlas atlas;
  private long windowStart = System.nanoTime();
  private int paints;
  private long totalNanos;
  private long maxNanos;
  private long glyphs;

  void record(long startNanos, int glyphCount) {
    if (!ENABLED) return;
    long now = System.nanoTime();
    long elapsed = now - startNanos;
    paints++;
    totalNanos += elapsed;
    maxNanos = Math.max(maxNanos, elapsed);
    glyphs += glyphCount;
    if (now - windowStart < REPORT_INTERVAL_NANOS) return;
    String cache =
        atlas == null
            ? ""
            : String.format(" atlas=%d masks (%.1f MB)", atlas.size(), atlas.bytes() / 1048576.0);
    LOG.info(
        String.format(
            "[CyberpunkEffects] %s: paints=%d avg=%dus max=%dus draws/paint=%d%s",
            name, paints, totalNanos / paints / 1000, maxNanos / 1000, glyphs / paints, cache));
    windowStart = now;
    paints = 0;
    totalNanos = 0;
    maxNanos = 0;
    glyphs = 0;
  }
}
