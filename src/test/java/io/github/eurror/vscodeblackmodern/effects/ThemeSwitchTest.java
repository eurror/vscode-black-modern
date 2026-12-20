package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.ui.UITheme;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.colors.impl.EditorColorsManagerImplKt;
import com.intellij.openapi.options.SchemeManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import java.awt.Color;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import kotlin.sequences.SequencesKt;

public class ThemeSwitchTest extends BasePlatformTestCase {
  private record Theme(String directory, String file, String scheme, Color background) {}

  public void testPreviewResolvesBundledEditorSchemes() throws Exception {
    for (Theme expected :
        List.of(
            new Theme("black", "black", "VSCode Black", new Color(0x000000)),
            new Theme("pastel", "pastel", "VSCode Pastel", new Color(0x292632)),
            new Theme("noir", "noir_city", "VSCode Noir City", new Color(0x050509)),
            new Theme("cyberpunk", "cyberpunk", "VSCode Cyberpunk", new Color(0x0C0A1B)),
            new Theme("christmas", "christmas", "VSCode Christmas", new Color(0x0D1711)),
            new Theme("christmas", "christmas_night", "Christmas Night", new Color(0x0E1A15)))) {
      String path =
          "/theme/" + expected.directory() + "/vscode_" + expected.file() + "_islands.theme.json";
      try (InputStream input = getClass().getResourceAsStream(path)) {
        assertNotNull(input);
        UITheme theme = UITheme.Companion.loadTempThemeFromJson(input, "Temp theme");
        assertEquals(expected.scheme(), theme.getEditorSchemeId());
        EditorColorsScheme scheme = null;
        for (SchemeManager.LoadBundleSchemeRequest<EditorColorsScheme> request :
            SequencesKt.asIterable(
                EditorColorsManagerImplKt.createLoadBundledSchemeRequests(
                    new HashMap<>(),
                    true,
                    name -> EditorColorsManager.getInstance().getScheme(name)))) {
          if (request.getPluginId().getIdString().equals("io.github.eurror.vscodeblackmodern")
              && request.getSchemeKey().equals(theme.getEditorSchemeId())) {
            scheme = request.createScheme();
            break;
          }
        }
        assertNotNull(path, scheme);
        assertEquals(path, expected.background(), scheme.getDefaultBackground());
      }
    }
  }
}
