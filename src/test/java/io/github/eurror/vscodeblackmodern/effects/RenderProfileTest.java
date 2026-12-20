package io.github.eurror.vscodeblackmodern.effects;

import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import junit.framework.TestCase;

public class RenderProfileTest extends TestCase {
  private final EffectsSettings.Values values = new EffectsSettings.Values();

  public void testSemanticSchemesUseFixedEffectsEvenWithZeroCustomSettings() {
    values.glowOpacity = 0;
    values.gradientHueShift = 0;
    for (String name : new String[] {"Rainy Noir", "Neon Overdrive"}) {
      RenderProfile profile = RenderProfile.resolve(name, values, false);
      assertTrue(profile.glowActive());
      assertTrue(profile.gradientActive());
      assertEquals(
          GlowAtlas.padding(name.equals("Neon Overdrive") ? 12 : 24), profile.glowPadding());
      assertEquals(1f, profile.glowOpacity(), 0f);
    }
    RenderProfile christmas = RenderProfile.resolve("Christmas Night", values, false);
    assertFalse(christmas.glowActive());
    assertTrue(christmas.gradientActive());
    RenderProfile cyberpunk = RenderProfile.resolve("VSCode Cyberpunk", values, false);
    assertFalse(cyberpunk.glowActive());
    assertFalse(cyberpunk.gradientActive());
  }

  public void testPowerSaveOverridesBuiltInAndOptedInSchemes() {
    values.allSchemes = true;
    for (String name : new String[] {"Rainy Noir", "Neon Overdrive", "Christmas Night", "Custom"}) {
      RenderProfile profile = RenderProfile.resolve(name, values, true);
      assertFalse(profile.glowActive());
      assertFalse(profile.gradientActive());
    }
  }

  public void testOtherSchemesKeepUsingTheConfiguredGlowRadius() {
    for (int configuredRadius : new int[] {1, 6, 13, EffectsSettings.MAX_RADIUS}) {
      values.glowRadius = configuredRadius;
      values.allSchemes = true;
      for (String name : new String[] {"Christmas Night", "VSCode Cyberpunk", "Custom"}) {
        RenderProfile profile = RenderProfile.resolve(name, values, false);
        assertTrue(profile.glowActive());
        assertEquals(name, GlowAtlas.padding(configuredRadius), profile.glowPadding());
      }
    }
  }
}
