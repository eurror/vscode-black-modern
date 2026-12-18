package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.event.EditorFactoryEvent;
import com.intellij.openapi.editor.event.EditorFactoryListener;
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
