package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.openapi.ui.ComboBox;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.util.ui.UIUtil;
import javax.swing.JComponent;

public class EffectsConfigurableTest extends BasePlatformTestCase {
  public void testPresetIsAppliedAndRestoredWhenSettingsAreReopened() throws Exception {
    EffectsSettings settings = EffectsSettings.getInstance();
    EffectsSettings.Values saved = settings.snapshot();
    EffectsConfigurable configurable = new EffectsConfigurable();
    try {
      JComponent first = configurable.createComponent();
      ComboBox<?> preset = UIUtil.findComponentOfType(first, ComboBox.class);
      assertNotNull(preset);
      String name = "Pine".equals(saved.gradientPreset) ? "Frost" : "Pine";
      preset.setSelectedItem(name);
      assertTrue(configurable.isModified());
      configurable.reset();
      assertEquals(saved.gradientPreset, preset.getSelectedItem());
      preset.setSelectedItem(name);
      configurable.apply();
      assertEquals(name, settings.snapshot().gradientPreset);
      configurable.disposeUIResources();
      JComponent reopened = configurable.createComponent();
      assertNotSame(first, reopened);
      assertFalse(configurable.isModified());
    } finally {
      configurable.disposeUIResources();
      settings.update(saved);
    }
  }
}
