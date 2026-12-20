package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.PowerSaveMode;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.util.Disposer;
import com.intellij.util.messages.MessageBusConnection;
import io.github.eurror.vscodeblackmodern.settings.EffectsSettings;
import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.TestOnly;

@Service(Service.Level.APP)
public final class EditorEffectsService implements Disposable {
  private final Map<Editor, EditorEffects> attached = new HashMap<>();
  private final GlowAtlas atlas = new GlowAtlas();
  private final EffectsSettings settings;

  public EditorEffectsService() {
    settings = EffectsSettings.getInstance();
    MessageBusConnection connection =
        ApplicationManager.getApplication().getMessageBus().connect(this);
    connection.subscribe(EffectsSettings.TOPIC, (EffectsSettings.Listener) this::refresh);
    connection.subscribe(EditorColorsManager.TOPIC, scheme -> refresh());
    connection.subscribe(PowerSaveMode.TOPIC, (PowerSaveMode.Listener) this::repaintAll);
    for (Editor editor : EditorFactory.getInstance().getAllEditors()) attach(editor);
  }

  public static @NotNull EditorEffectsService getInstance() {
    return ApplicationManager.getApplication().getService(EditorEffectsService.class);
  }

  public void attach(@NotNull Editor editor) {
    if (!(editor instanceof EditorEx editorEx)
        || editor.isDisposed()
        || attached.containsKey(editor)) return;
    if (editor.getEditorKind() != EditorKind.MAIN_EDITOR) return;
    EditorEffects effects = new EditorEffects(editorEx, settings, atlas);
    Disposer.register(this, effects);
    attached.put(editor, effects);
  }

  public void detach(@NotNull Editor editor) {
    EditorEffects effects = attached.remove(editor);
    if (effects != null) Disposer.dispose(effects);
  }

  @Override
  public void dispose() {
    attached.clear();
    atlas.close();
  }

  @TestOnly
  GlowAtlas atlas() {
    return atlas;
  }

  private void refresh() {
    atlas.clear();
    repaintAll();
  }

  private void repaintAll() {
    for (Editor editor : attached.keySet()) editor.getContentComponent().repaint();
  }
}
