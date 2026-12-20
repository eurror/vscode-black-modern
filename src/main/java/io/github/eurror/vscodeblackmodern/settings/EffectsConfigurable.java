package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.DynamicBundle;
import com.intellij.openapi.options.ConfigurableBase;
import com.intellij.openapi.options.ConfigurableUi;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.UIUtil;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.NotNull;

public final class EffectsConfigurable
    extends ConfigurableBase<ConfigurableUi<EffectsSettings>, EffectsSettings> {
  private static final DynamicBundle BUNDLE =
      new DynamicBundle(EffectsConfigurable.class, "messages.EffectsBundle");

  public EffectsConfigurable() {
    super(
        "io.github.eurror.vscodeblackmodern.effects",
        BUNDLE.getMessage("settings.effects.display.name"),
        null);
  }

  @Override
  protected @NotNull EffectsSettings getSettings() {
    return EffectsSettings.getInstance();
  }

  @Override
  protected @NotNull ConfigurableUi<EffectsSettings> createUi() {
    Form form = new Form();
    form.reset(getSettings());
    return form;
  }

  private static final class Form implements ConfigurableUi<EffectsSettings> {
    private final JBCheckBox glowEnabled = new JBCheckBox(BUNDLE.getMessage("settings.glow"));
    private final JSpinner glowRadius =
        spinner(EffectsSettings.MIN_RADIUS, EffectsSettings.MAX_RADIUS, 1);
    private final JSpinner glowOpacity = spinner(0, 100, 5);
    private final JBCheckBox gradientEnabled =
        new JBCheckBox(BUNDLE.getMessage("settings.gradient"));
    private final JSpinner gradientHueShift =
        spinner(-EffectsSettings.MAX_HUE_SHIFT, EffectsSettings.MAX_HUE_SHIFT, 5);
    private final ComboBox<String> gradientPreset =
        new ComboBox<>(ChristmasGradientPresets.names().toArray(String[]::new));
    private final GradientPreview gradientPreview = new GradientPreview();
    private final JBCheckBox allSchemes = new JBCheckBox(BUNDLE.getMessage("settings.all.schemes"));
    private final JComponent component;

    Form() {
      gradientPreset.addActionListener(
          _ -> gradientPreview.setPreset((String) gradientPreset.getSelectedItem()));
      glowEnabled.addItemListener(_ -> updateEnabledState());
      gradientEnabled.addItemListener(_ -> updateEnabledState());
      JPanel panel =
          FormBuilder.createFormBuilder()
              .addComponent(glowEnabled)
              .addLabeledComponent(BUNDLE.getMessage("settings.glow.radius"), glowRadius)
              .addLabeledComponent(BUNDLE.getMessage("settings.glow.opacity"), glowOpacity)
              .addSeparator()
              .addComponent(gradientEnabled)
              .addLabeledComponent(BUNDLE.getMessage("settings.gradient.preset"), gradientPreset)
              .addLabeledComponent(BUNDLE.getMessage("settings.gradient.preview"), gradientPreview)
              .addLabeledComponent(BUNDLE.getMessage("settings.gradient.hue"), gradientHueShift)
              .addComponent(note(BUNDLE.getMessage("settings.palette.description")))
              .addComponent(note(BUNDLE.getMessage("settings.rainy.description")))
              .addSeparator()
              .addComponent(allSchemes)
              .addComponent(note(BUNDLE.getMessage("settings.power.save")))
              .addComponentFillVertically(new JPanel(), 0)
              .getPanel();
      component = new JBScrollPane(panel);
    }

    private static JSpinner spinner(int min, int max, int step) {
      return new JSpinner(new SpinnerNumberModel(min, min, max, step));
    }

    private static JBLabel note(@Nls String text) {
      return new JBLabel(text, UIUtil.ComponentStyle.SMALL, UIUtil.FontColor.BRIGHTER);
    }

    @Override
    public @NotNull JComponent getComponent() {
      return component;
    }

    @Override
    public boolean isModified(@NotNull EffectsSettings settings) {
      return !values().equals(settings.getState());
    }

    @Override
    public void apply(@NotNull EffectsSettings settings) {
      settings.update(values());
    }

    @Override
    public void reset(@NotNull EffectsSettings settings) {
      EffectsSettings.Values values = settings.getState();
      glowEnabled.setSelected(values.glowEnabled);
      glowRadius.setValue(values.glowRadius);
      glowOpacity.setValue(values.glowOpacity);
      gradientEnabled.setSelected(values.gradientEnabled);
      gradientHueShift.setValue(values.gradientHueShift);
      gradientPreset.setSelectedItem(values.gradientPreset);
      allSchemes.setSelected(values.allSchemes);
      updateEnabledState();
    }

    private EffectsSettings.Values values() {
      EffectsSettings.Values values = new EffectsSettings.Values();
      values.glowEnabled = glowEnabled.isSelected();
      values.glowRadius = (Integer) glowRadius.getValue();
      values.glowOpacity = (Integer) glowOpacity.getValue();
      values.gradientEnabled = gradientEnabled.isSelected();
      values.gradientHueShift = (Integer) gradientHueShift.getValue();
      values.gradientPreset = (String) gradientPreset.getSelectedItem();
      values.allSchemes = allSchemes.isSelected();
      return values;
    }

    private void updateEnabledState() {
      glowRadius.setEnabled(glowEnabled.isSelected());
      glowOpacity.setEnabled(glowEnabled.isSelected());
      gradientHueShift.setEnabled(gradientEnabled.isSelected());
      gradientPreset.setEnabled(gradientEnabled.isSelected());
    }
  }
}
