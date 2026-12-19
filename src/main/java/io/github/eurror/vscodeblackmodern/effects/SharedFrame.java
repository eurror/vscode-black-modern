package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.openapi.editor.ex.EditorEx;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import org.jetbrains.annotations.Nullable;

final class SharedFrame {
  private @Nullable TextRuns.Frame frame;
  private @Nullable Rectangle clip;
  private @Nullable FontRenderContext frc;
  private long stamp;

  void publish(EditorEx editor, Rectangle clip, FontRenderContext frc, TextRuns.Frame frame) {
    this.frame = frame;
    this.clip = new Rectangle(clip);
    this.frc = frc;
    this.stamp = editor.getDocument().getModificationStamp();
  }

  void clear() {
    frame = null;
    clip = null;
    frc = null;
  }

  @Nullable
  TextRuns.Frame take(EditorEx editor, Rectangle clip, FontRenderContext frc) {
    TextRuns.Frame taken = frame;
    boolean matches =
        taken != null
            && clip.equals(this.clip)
            && frc.equals(this.frc)
            && stamp == editor.getDocument().getModificationStamp();
    clear();
    return matches ? taken : null;
  }
}
