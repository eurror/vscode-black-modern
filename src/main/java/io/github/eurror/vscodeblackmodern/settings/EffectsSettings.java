package io.github.eurror.vscodeblackmodern.settings;

import com.intellij.ide.PowerSaveMode;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.SettingsCategory;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.options.Scheme;
import com.intellij.util.messages.Topic;
import java.util.Objects;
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

  static final int MIN_RADIUS = 1;
  public static final int MAX_RADIUS = 24;
  static final int MAX_HUE_SHIFT = 180;

  public interface Listener {
    void effectsSettingsChanged();
  }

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

    @Override
    public boolean equals(Object o) {
      return o instanceof Values v
          && glowEnabled == v.glowEnabled
          && glowRadius == v.glowRadius
          && glowOpacity == v.glowOpacity
          && gradientEnabled == v.gradientEnabled
          && gradientHueShift == v.gradientHueShift
          && Objects.equals(gradientPreset, v.gradientPreset)
          && allSchemes == v.allSchemes;
    }

    @Override
    public int hashCode() {
      return Objects.hash(
          glowEnabled,
          glowRadius,
          glowOpacity,
          gradientEnabled,
          gradientHueShift,
          gradientPreset,
          allSchemes);
    }
  }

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

  public boolean glowActive(@NotNull Editor editor) {
    return values.glowEnabled
        && (values.glowOpacity > 0 || rainyNoir(editor) || neonOverdrive(editor))
        && appliesTo(editor);
  }

  public boolean gradientActive(@NotNull Editor editor) {
    return values.gradientEnabled
        && (values.gradientHueShift != 0
            || christmasNight(editor)
            || rainyNoir(editor)
            || neonOverdrive(editor))
        && appliesTo(editor);
  }

  public boolean christmasNightActive(@NotNull Editor editor) {
    return appliesTo(editor) && christmasNight(editor);
  }

  public boolean rainyNoirActive(@NotNull Editor editor) {
    return appliesTo(editor) && rainyNoir(editor);
  }

  public boolean neonOverdriveActive(@NotNull Editor editor) {
    return appliesTo(editor) && neonOverdrive(editor);
  }

  public int glowRadius() {
    return values.glowRadius;
  }

  public float glowOpacity() {
    return values.glowOpacity / 100f;
  }

  public int gradientHueShift() {
    return values.gradientHueShift;
  }

  @NotNull
  public String gradientPreset() {
    return values.gradientPreset;
  }

  private boolean appliesTo(@NotNull Editor editor) {
    if (PowerSaveMode.isEnabled()) return false;
    if (values.allSchemes) return true;
    EditorColorsScheme scheme = editor.getColorsScheme();
    String name = Scheme.getBaseName(scheme.getName());
    return CYBERPUNK_SCHEME.equals(name)
        || CHRISTMAS_NIGHT_SCHEME.equals(name)
        || RAINY_NOIR_SCHEME.equals(name)
        || NEON_OVERDRIVE_SCHEME.equals(name);
  }

  private static boolean christmasNight(@NotNull Editor editor) {
    return CHRISTMAS_NIGHT_SCHEME.equals(Scheme.getBaseName(editor.getColorsScheme().getName()));
  }

  private static boolean rainyNoir(@NotNull Editor editor) {
    return RAINY_NOIR_SCHEME.equals(Scheme.getBaseName(editor.getColorsScheme().getName()));
  }

  private static boolean neonOverdrive(@NotNull Editor editor) {
    return NEON_OVERDRIVE_SCHEME.equals(Scheme.getBaseName(editor.getColorsScheme().getName()));
  }
}
