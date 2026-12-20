package io.github.eurror.vscodeblackmodern.integration;

import com.intellij.ide.plugins.DynamicPluginListener;
import com.intellij.ide.plugins.IdeaPluginDescriptor;
import io.github.eurror.vscodeblackmodern.effects.EditorEffectsService;
import org.jetbrains.annotations.NotNull;

final class EffectsPluginListener implements DynamicPluginListener {
  private static final String PLUGIN_ID = "io.github.eurror.vscodeblackmodern";

  @Override
  public void pluginLoaded(@NotNull IdeaPluginDescriptor pluginDescriptor) {
    if (PLUGIN_ID.equals(pluginDescriptor.getPluginId().getIdString()))
      EditorEffectsService.getInstance();
  }
}
