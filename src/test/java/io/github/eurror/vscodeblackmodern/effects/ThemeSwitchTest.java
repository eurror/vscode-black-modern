package io.github.eurror.vscodeblackmodern.effects;

import com.intellij.ide.ui.UITheme;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.colors.impl.EditorColorsManagerImplKt;
import com.intellij.openapi.options.SchemeManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import java.awt.Color;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import kotlin.sequences.SequencesKt;

public class ThemeSwitchTest extends BasePlatformTestCase {
  private record Theme(String directory, String file, String scheme, Color background) {}

  public void testRainyNoirThemeProviderReferencesItsRegisteredEditorScheme() throws Exception {
    String path = "/theme/rainy-noir/vscode_rainy_noir_islands.theme.json";
    try (InputStream input = getClass().getResourceAsStream(path)) {
      assertNotNull(path, input);
      UITheme theme = UITheme.Companion.loadTempThemeFromJson(input, "Rainy Noir test");
      assertEquals("Rainy Noir", theme.getEditorSchemeId());
      String plugin;
      try (InputStream descriptor = getClass().getResourceAsStream("/META-INF/plugin.xml")) {
        assertNotNull(descriptor);
        plugin = new String(descriptor.readAllBytes(), StandardCharsets.UTF_8);
      }
      assertTrue(plugin.contains("<bundledColorScheme id=\"Rainy Noir\""));
      assertTrue(plugin.contains("/theme/rainy-noir/vscode_rainy_noir.xml"));
      try (InputStream scheme =
          getClass().getResourceAsStream("/theme/rainy-noir/vscode_rainy_noir.xml")) {
        assertNotNull(scheme);
        assertEquals(
            theme.getEditorSchemeId(),
            DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(scheme)
                .getDocumentElement()
                .getAttribute("name"));
      }
    }
  }

  public void testPreviewResolvesBundledEditorSchemes() throws Exception {
    for (Theme expected :
        List.of(
            new Theme("black", "black", "VSCode Black", new Color(0x000000)),
            new Theme("pastel", "pastel", "VSCode Pastel", new Color(0x292632)),
            new Theme("noir", "noir_city", "VSCode Noir City", new Color(0x050509)),
            new Theme("cyberpunk", "cyberpunk", "VSCode Cyberpunk", new Color(0x0C0A1B)),
            new Theme("christmas", "christmas", "VSCode Christmas", new Color(0x0D1711)),
            new Theme("christmas", "christmas_night", "Christmas Night", new Color(0x0E1A15)),
            new Theme("rainy-noir", "rainy_noir", "Rainy Noir", new Color(0x0F1113)))) {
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
