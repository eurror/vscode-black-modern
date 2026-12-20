package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.SettingsCategory;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.messages.Topic;
import lombok.EqualsAndHashCode;
import org.jetbrains.annotations.NotNull;

@Service(Service.Level.APP)
@State(
    name = "VSCodeCyberpunkEffects",
    storages = @Storage("vscodeCyberpunkEffects.xml"),
    category = SettingsCategory.UI)
public final class EffectsSettings implements PersistentStateComponent<EffectsSettings.Values> {
  public static final String CYBERPUNK_SCHEME = "VSCode Cyberpunk";
  public static final String CHRISTMAS_NIGHT_SCHEME = "Christmas Night";
  public static final String RAINY_NOIR_SCHEME = "Rainy Noir";
  public static final String NEON_OVERDRIVE_SCHEME = "Neon Overdrive";
  public static final Topic<Listener> TOPIC =
      new Topic<>(Listener.class, Topic.BroadcastDirection.NONE);
  public static final int MAX_RADIUS = 24;
  static final int MIN_RADIUS = 1;
  static final int MAX_HUE_SHIFT = 180;
  private Values values = new Values();

  public static @NotNull EffectsSettings getInstance() {
    return ApplicationManager.getApplication().getService(EffectsSettings.class);
  }

  @Override
  public @NotNull Values getState() {
    return values;
  }

  @Override
  public void loadState(@NotNull Values state) {
    values = state.normalized();
  }

  @NotNull
  public Values snapshot() {
    return values.copy();
  }

  public void update(@NotNull Values newValues) {
    Values normalized = newValues.normalized();
    if (normalized.equals(values)) return;
    values = normalized;
    ApplicationManager.getApplication()
        .getMessageBus()
        .syncPublisher(TOPIC)
        .effectsSettingsChanged();
  }

  public interface Listener {
    void effectsSettingsChanged();
  }

  @EqualsAndHashCode
  public static final class Values {
    public boolean glowEnabled = true;
    public int glowRadius = 6;
    public int glowOpacity = 60;
    public boolean gradientEnabled = true;
    public int gradientHueShift = 45;
    public String gradientPreset = ChristmasGradientPresets.DEFAULT;
    public boolean allSchemes = false;

    Values copy() {
      Values copy = new Values();
      copy.glowEnabled = glowEnabled;
      copy.glowRadius = glowRadius;
      copy.glowOpacity = glowOpacity;
      copy.gradientEnabled = gradientEnabled;
      copy.gradientHueShift = gradientHueShift;
      copy.gradientPreset = gradientPreset;
      copy.allSchemes = allSchemes;
      return copy;
    }

    Values normalized() {
      Values copy = copy();
      copy.glowRadius = Math.clamp(glowRadius, MIN_RADIUS, MAX_RADIUS);
      copy.glowOpacity = Math.clamp(glowOpacity, 0, 100);
      copy.gradientHueShift = Math.clamp(gradientHueShift, -MAX_HUE_SHIFT, MAX_HUE_SHIFT);
      if (!ChristmasGradientPresets.contains(copy.gradientPreset))
        copy.gradientPreset = ChristmasGradientPresets.DEFAULT;
      return copy;
    }
  }
}
