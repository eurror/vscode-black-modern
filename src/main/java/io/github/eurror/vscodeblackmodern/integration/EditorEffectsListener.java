package io.github.eurror.vscodeblackmodern.integration;

import com.intellij.openapi.editor.event.EditorFactoryEvent;
import com.intellij.openapi.editor.event.EditorFactoryListener;
import io.github.eurror.vscodeblackmodern.effects.EditorEffectsService;
import org.jetbrains.annotations.NotNull;

final class EditorEffectsListener implements EditorFactoryListener {
  @Override
  public void editorCreated(@NotNull EditorFactoryEvent event) {
    EditorEffectsService.getInstance().attach(event.getEditor());
  }

  @Override
  public void editorReleased(@NotNull EditorFactoryEvent event) {
    EditorEffectsService.getInstance().detach(event.getEditor());
  }
}
