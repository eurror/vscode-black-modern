package io.github.eurror.vscodeblackmodern.effects;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import junit.framework.TestCase;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public class ThemeResourcesTest extends TestCase {
  public void testChristmasThemeHasRegisteredPresetColorsAndSyntaxPalette() throws Exception {
    String plugin = resource("/META-INF/plugin.xml");
    assertTrue(plugin.contains("<bundledColorScheme id=\"Christmas Night\""));
    assertTrue(plugin.contains("vscode_christmas_night_islands.theme.json"));

    JsonObject ui =
        JsonParser.parseString(resource("/theme/christmas/vscode_christmas_night_islands.theme.json"))
            .getAsJsonObject();
    JsonObject uiColors = ui.getAsJsonObject("colors");
    assertEquals("#0E1A15", uiColors.get("editorBackground").getAsString());
    assertEquals("#0A140F", uiColors.get("background").getAsString());
    assertEquals("#1F3A2C", uiColors.get("selection").getAsString());
    assertEquals("#1C2B23", uiColors.get("border").getAsString());
    assertEquals("#F4D35E", uiColors.get("focusBorder").getAsString());

    Element scheme =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(getClass().getResourceAsStream("/theme/christmas/vscode_christmas_night.xml"))
            .getDocumentElement();
    assertEquals("Christmas Night", scheme.getAttribute("name"));
    assertEquals("e8e4d9", optionValue(scheme, "TEXT", "FOREGROUND"));
    assertEquals("0e1a15", optionValue(scheme, "TEXT", "BACKGROUND"));
    assertEquals("f25563", optionValue(scheme, "DEFAULT_KEYWORD", "FOREGROUND"));
    assertEquals("7bc67e", optionValue(scheme, "DEFAULT_STRING", "FOREGROUND"));
    assertEquals("f4d35e", optionValue(scheme, "DEFAULT_FUNCTION_CALL", "FOREGROUND"));
    assertEquals("8ecae6", optionValue(scheme, "DEFAULT_CLASS_NAME", "FOREGROUND"));
    assertEquals("ffb347", optionValue(scheme, "DEFAULT_NUMBER", "FOREGROUND"));
    assertEquals("e0c9a6", optionValue(scheme, "DEFAULT_PARAMETER", "FOREGROUND"));
    assertEquals("6b8a7a", optionValue(scheme, "DEFAULT_LINE_COMMENT", "FOREGROUND"));
    assertEquals("2", optionValue(scheme, "ERRORS_ATTRIBUTES", "EFFECT_TYPE"));
    assertEquals("2", optionValue(scheme, "WARNING_ATTRIBUTES", "EFFECT_TYPE"));

    assertContrast("E8E4D9", "0E1A15", 4.5);
    assertContrast("F25563", "0E1A15", 4.5);
    assertContrast("7BC67E", "0E1A15", 4.5);
    assertContrast("F4D35E", "0E1A15", 4.5);
    assertContrast("8ECAE6", "0E1A15", 4.5);
    assertContrast("6B8A7A", "0E1A15", 3.0);
  }

  private String resource(String path) throws Exception {
    try (InputStream input = getClass().getResourceAsStream(path)) {
      assertNotNull(path, input);
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static String optionValue(Element root, String optionName, String childName) {
    NodeList options = root.getElementsByTagName("option");
    for (int i = 0; i < options.getLength(); i++) {
      Element option = (Element) options.item(i);
      if (!optionName.equals(option.getAttribute("name"))) continue;
      NodeList children = option.getElementsByTagName("option");
      for (int j = 0; j < children.getLength(); j++) {
        Element child = (Element) children.item(j);
        if (childName.equals(child.getAttribute("name"))) return child.getAttribute("value");
      }
    }
    return "";
  }

  private static void assertContrast(String foreground, String background, double minimum) {
    assertTrue(
        foreground + " contrast",
        contrast(Integer.parseInt(foreground, 16), Integer.parseInt(background, 16)) >= minimum);
  }

  private static double contrast(int foreground, int background) {
    double light = luminance(foreground);
    double dark = luminance(background);
    return (Math.max(light, dark) + 0.05) / (Math.min(light, dark) + 0.05);
  }

  private static double luminance(int rgb) {
    double red = linear((rgb >> 16) & 255);
    double green = linear((rgb >> 8) & 255);
    double blue = linear(rgb & 255);
    return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
  }

  private static double linear(int channel) {
    double value = channel / 255.0;
    return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
  }

  public void testEditorBackgroundAndSyntaxAttributes() throws Exception {
    Set<String> syntaxAttributes =
        Set.of(
            "DART_SECONDARY_KEYWORD_WITH_BG",
            "DEFAULT_SECONDARY_KEYWORD_WITH_BG",
            "JS.FROM_KEYWORD",
            "PY.CLASS_REFERENCE",
            "PY.Jupyter.CLASS_REFERENCE",
            "PY.FUNCTION_CALL",
            "PY.Jupyter.FUNCTION_CALL",
            "PY.IMPORTS",
            "PY.Jupyter.IMPORTS",
            "PY.SECONDARY_KEYWORD_WITH_BG",
            "PY.Jupyter.SECONDARY_KEYWORD_WITH_BG",
            "ReSharper.ASP_NET_RAZOR_CODE_BLOCK",
            "TS.FROM_KEYWORD",
            "XML_PROLOGUE",
            "XML_TAG");
    for (String theme : List.of("black", "pastel", "noir", "cyberpunk", "christmas", "christmas_night")) {
      String directory = theme.equals("christmas_night") ? "christmas" : theme;
      String name = theme.equals("noir") ? "noir_city" : theme;
      String themePath = "/theme/" + directory + "/vscode_" + name + "_islands.theme.json";
      JsonObject json;
      try (InputStream input = getClass().getResourceAsStream(themePath)) {
        assertNotNull(themePath, input);
        json =
            JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                .getAsJsonObject();
      }
      JsonObject colors = json.getAsJsonObject("colors");
      for (String key : colors.keySet()) {
        assertTrue(
            themePath + ": invalid color " + key,
            colors.get(key).getAsString().matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"));
      }
      String expected =
          colors.get(colors.has("editorBackground") ? "editorBackground" : "background")
              .getAsString()
              .substring(1);
      String schemePath = "/theme/" + directory + "/vscode_" + name + ".xml";
      try (InputStream input = getClass().getResourceAsStream(schemePath)) {
        assertNotNull(schemePath, input);
        Element root =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input).getDocumentElement();
        assertEquals(schemePath, root.getAttribute("name"), json.get("editorScheme").getAsString());
        NodeList attributes =
            ((Element) root.getElementsByTagName("attributes").item(0))
                .getElementsByTagName("option");
        boolean foundText = false;
        int foundSyntax = 0;
        for (int i = 0; i < attributes.getLength(); i++) {
          Element option = (Element) attributes.item(i);
          String attribute = option.getAttribute("name");
          if (!attribute.equals("TEXT") && !syntaxAttributes.contains(attribute)) continue;
          NodeList children = option.getElementsByTagName("option");
          boolean hasBackground = false;
          for (int j = 0; j < children.getLength(); j++) {
            Element child = (Element) children.item(j);
            if (!child.getAttribute("name").equals("BACKGROUND")) continue;
            hasBackground = true;
            if (attribute.equals("TEXT"))
              assertTrue(
                  schemePath + ": unexpected TEXT background",
                  expected.equalsIgnoreCase(child.getAttribute("value")));
          }
          if (attribute.equals("TEXT")) {
            foundText = hasBackground;
          } else {
            foundSyntax++;
            assertFalse(
                schemePath + ": " + attribute + " overrides editor highlighting", hasBackground);
          }
        }
        assertTrue(schemePath + ": missing TEXT background", foundText);
        assertEquals(schemePath, syntaxAttributes.size(), foundSyntax);
      }
    }
  }
}
