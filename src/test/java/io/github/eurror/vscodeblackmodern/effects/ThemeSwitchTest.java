package io.github.eurror.vscodeblackmodern.effects;

import com.google.gson.JsonParser;
import com.intellij.ide.plugins.DynamicPlugins;
import com.intellij.ide.plugins.PluginMainDescriptor;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.util.JDOMUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import java.awt.Color;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.jdom.Element;

public class ThemeSwitchTest extends BasePlatformTestCase {
  private Element extensions() throws Exception {
    try (InputStream descriptor = getClass().getResourceAsStream("/META-INF/plugin.xml")) {
      assertNotNull(descriptor);
      return JDOMUtil.load(descriptor).getChild("extensions");
    }
  }

  // Only the IDE's internal validator can check the loaded plugin; this test is not packaged.
  @SuppressWarnings("JetBrainsInternalApiUsage")
  public void testPluginIsEligibleForUnloadingWithoutRestart() {
    var plugin = PluginManagerCore.getPlugin(PluginId.getId("io.github.eurror.vscodeblackmodern"));
    assertTrue(plugin instanceof PluginMainDescriptor);
    String reason =
        DynamicPlugins.INSTANCE.validateCanUnloadWithoutRestart((PluginMainDescriptor) plugin);
    assertNull(reason, reason);
  }

  public void testPreviewResolvesBundledEditorSchemes() throws Exception {
    Element extensions = extensions();
    Map<String, Color> backgrounds =
        Map.of(
            "VSCode Black", new Color(0x000000),
            "Christmas Night", new Color(0x0E1A15),
            "Rainy Noir", new Color(0x0F1113),
            "Neon Overdrive", new Color(0x0D0B1A));
    Map<String, String> schemes = new HashMap<>();
    for (Element entry : extensions.getChildren("bundledColorScheme")) {
      assertNull(schemes.put(entry.getAttributeValue("id"), entry.getAttributeValue("path")));
    }
    assertEquals(backgrounds.keySet(), schemes.keySet());
    for (Element provider : extensions.getChildren("themeProvider")) {
      String path = provider.getAttributeValue("path");
      try (InputStream input = getClass().getResourceAsStream(path)) {
        assertNotNull(path, input);
        String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        String schemeId =
            JsonParser.parseString(json).getAsJsonObject().get("editorScheme").getAsString();
        String schemePath = schemes.remove(schemeId);
        assertNotNull(path, schemePath);
        try (InputStream xml = getClass().getResourceAsStream(schemePath)) {
          assertNotNull(schemePath, xml);
          EditorColorsScheme scheme =
              (EditorColorsScheme) EditorColorsManager.getInstance().getGlobalScheme().clone();
          scheme.readExternal(JDOMUtil.load(xml));
          assertEquals(path, schemeId, scheme.getName());
          assertEquals(path, backgrounds.get(schemeId), scheme.getDefaultBackground());
        }
      }
    }
    assertTrue("Unreferenced schemes: " + schemes, schemes.isEmpty());
  }
}
