package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.DynamicBundle;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.UIUtil;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.NotNull;

public final class EffectsConfigurable implements Configurable {
  private static final DynamicBundle BUNDLE =
      new DynamicBundle(EffectsConfigurable.class, "messages.EffectsBundle");

  private JBCheckBox glowEnabled;
  private JSpinner glowRadius;
  private JSpinner glowOpacity;
  private JBCheckBox gradientEnabled;
  private JSpinner gradientHueShift;
  private ComboBox<String> gradientPreset;
  private ChristmasGradientPresets.Preview gradientPreview;
  private JBCheckBox allSchemes;
  private JPanel panel;

  @Override
  public @Nls String getDisplayName() {
    return BUNDLE.getMessage("settings.effects.display.name");
  }

  @Override
  public @NotNull JComponent createComponent() {
    glowEnabled = new JBCheckBox("Glow behind text");
    glowRadius =
        new JSpinner(
            new SpinnerNumberModel(6, EffectsSettings.MIN_RADIUS, EffectsSettings.MAX_RADIUS, 1));
    glowOpacity = new JSpinner(new SpinnerNumberModel(60, 0, 100, 5));
    gradientEnabled = new JBCheckBox("Text gradient");
    gradientHueShift =
        new JSpinner(
            new SpinnerNumberModel(
                45, -EffectsSettings.MAX_HUE_SHIFT, EffectsSettings.MAX_HUE_SHIFT, 5));
    gradientPreset = new ComboBox<>(ChristmasGradientPresets.names().toArray(String[]::new));
    gradientPreview = new ChristmasGradientPresets.Preview();
    gradientPreset.addActionListener(
        _ -> gradientPreview.setPreset((String) gradientPreset.getSelectedItem()));
    allSchemes =
        new JBCheckBox(
            "Apply custom effects to every scheme, including schemes outside Cyberpunk, Christmas Night, and Rainy Noir");
    glowEnabled.addItemListener(_ -> updateEnabledState());
    gradientEnabled.addItemListener(_ -> updateEnabledState());
    panel =
        FormBuilder.createFormBuilder()
            .addComponent(glowEnabled)
            .addLabeledComponent("Glow radius (px):", glowRadius)
            .addLabeledComponent("Cyberpunk / custom glow opacity (%):", glowOpacity)
            .addSeparator()
            .addComponent(gradientEnabled)
            .addLabeledComponent("Christmas Night gradient preset:", gradientPreset)
            .addLabeledComponent("Gradient preview:", gradientPreview)
            .addLabeledComponent("Cyberpunk gradient hue shift (°):", gradientHueShift)
            .addComponent(
                new JBLabel(
                    "Christmas Night uses token-specific preset stops and fixed RGBA glow colors. "
                        + "Rainy Noir uses fixed semantic gradients, selective glow, and diagnostic-only error effects. "
                        + "Neon Overdrive uses full cyberpunk semantic gradients and fixed RGBA glow. "
                        + "The Islands theme API only supports solid UI accents; Garland is preview-only.",
                    UIUtil.ComponentStyle.SMALL,
                    UIUtil.FontColor.BRIGHTER))
            .addComponent(
                new JBLabel(
                    "Rainy Noir gradients: Headlights—keywords; Streetlamp—functions; Fog—types; "
                        + "Drizzle—numbers and strings; Neon Sign—semantic error ranges.",
                    UIUtil.ComponentStyle.SMALL,
                    UIUtil.FontColor.BRIGHTER))
            .addSeparator()
            .addComponent(allSchemes)
            .addComponent(
                new JBLabel(
                    "Effects are paused while Power Save Mode is on.",
                    UIUtil.ComponentStyle.SMALL,
                    UIUtil.FontColor.BRIGHTER))
            .addComponentFillVertically(new JPanel(), 0)
            .getPanel();
    reset();
    return panel;
  }

  @Override
  public boolean isModified() {
    return !values().equals(EffectsSettings.getInstance().snapshot());
  }

  @Override
  public void apply() {
    EffectsSettings.getInstance().update(values());
  }

  @Override
  public void reset() {
    EffectsSettings.Values values = EffectsSettings.getInstance().snapshot();
    glowEnabled.setSelected(values.glowEnabled);
    glowRadius.setValue(values.glowRadius);
    glowOpacity.setValue(values.glowOpacity);
    gradientEnabled.setSelected(values.gradientEnabled);
    gradientHueShift.setValue(values.gradientHueShift);
    gradientPreset.setSelectedItem(values.gradientPreset);
    gradientPreview.setPreset(values.gradientPreset);
    allSchemes.setSelected(values.allSchemes);
    updateEnabledState();
  }

  @Override
  public void disposeUIResources() {
    panel = null;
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
    return values.normalized();
  }

  private void updateEnabledState() {
    glowRadius.setEnabled(glowEnabled.isSelected());
    glowOpacity.setEnabled(glowEnabled.isSelected());
    gradientHueShift.setEnabled(gradientEnabled.isSelected());
    gradientPreset.setEnabled(gradientEnabled.isSelected());
  }
}
