package io.github.eurror.vscodeblackmodern.effects;

import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import junit.framework.TestCase;

public class EditorEffectsInvalidationTest extends TestCase {
  public void testRainyNoirInvalidationCoversItsMaximumGlowRadius() {
    assertEquals(
        GlowAtlas.padding(EffectsSettings.MAX_RADIUS),
        EditorEffects.glowInvalidationPadding(true, 6));
    assertEquals(37, GlowAtlas.padding(EffectsSettings.MAX_RADIUS));
  }

  public void testOtherSchemesKeepUsingTheConfiguredGlowRadius() {
    for (int configuredRadius : new int[] {1, 6, 13, EffectsSettings.MAX_RADIUS}) {
      int expected = GlowAtlas.padding(configuredRadius);
      assertEquals(
          "Christmas Night, Cyberpunk, or custom scheme at radius " + configuredRadius,
          expected,
          EditorEffects.glowInvalidationPadding(false, configuredRadius));
    }
  }
}
