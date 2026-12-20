package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.util.xmlb.XmlSerializer;
import java.util.List;
import java.util.function.Consumer;
import junit.framework.TestCase;

public class EffectsSettingsTest extends TestCase {
  public void testValuesEqualityIncludesEverySetting() {
    EffectsSettings.Values original = new EffectsSettings.Values();
    EffectsSettings.Values equal = original.copy();
    assertEquals(original, equal);
    assertEquals(original.hashCode(), equal.hashCode());

    List<Consumer<EffectsSettings.Values>> changes =
        List.of(
            values -> values.glowEnabled = false,
            values -> values.glowRadius++,
            values -> values.glowOpacity++,
            values -> values.gradientEnabled = false,
            values -> values.gradientHueShift++,
            values -> values.gradientPreset = null,
            values -> values.allSchemes = true);
    for (Consumer<EffectsSettings.Values> change : changes) {
      EffectsSettings.Values different = original.copy();
      change.accept(different);
      org.junit.Assert.assertNotEquals(original, different);
      org.junit.Assert.assertNotEquals(different, original);
    }
  }

  public void testValuesRemainSerializable() {
    EffectsSettings.Values original = new EffectsSettings.Values();
    original.glowEnabled = false;
    original.glowRadius = 12;
    original.glowOpacity = 30;
    original.gradientEnabled = false;
    original.gradientHueShift = -30;
    original.gradientPreset = "Frost";
    original.allSchemes = true;

    EffectsSettings.Values restored =
        XmlSerializer.deserialize(XmlSerializer.serialize(original), EffectsSettings.Values.class);
    assertEquals(original, restored);
    assertEquals(original.hashCode(), restored.hashCode());
  }
}
