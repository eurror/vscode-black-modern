package io.github.eurror.vscodeblackmodern.effects;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.eurror.vscodeblackmodern.settings.EffectsConfigurable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import junit.framework.TestCase;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public class ThemeResourcesTest extends TestCase {
  public void testEffectsConfigurableDisplayNameUsesResourceBundle() throws Exception {
    Element plugin =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(getClass().getResourceAsStream("/META-INF/plugin.xml"))
            .getDocumentElement();
    Element configurable =
        (Element) plugin.getElementsByTagName("applicationConfigurable").item(0);
    ResourceBundle bundle = ResourceBundle.getBundle(configurable.getAttribute("bundle"));
    String displayName = bundle.getString(configurable.getAttribute("key"));
    assertEquals("VSCode Editor Effects", displayName);
    assertEquals(displayName, new EffectsConfigurable().getDisplayName());
  }

  public void testRainyNoirUiAndSyntaxPaletteMatchTheSpecification() throws Exception {
    String plugin = resource("/META-INF/plugin.xml");
    assertTrue(plugin.contains("<bundledColorScheme id=\"Rainy Noir\""));
    assertTrue(plugin.contains("vscode_rainy_noir_islands.theme.json"));
    assertTrue(plugin.contains("Rainy Noir"));

    JsonObject ui =
        JsonParser.parseString(resource("/theme/rainy-noir/vscode_rainy_noir_islands.theme.json"))
            .getAsJsonObject();
    assertEquals("Rainy Noir", ui.get("editorScheme").getAsString());
    JsonObject colors = ui.getAsJsonObject("colors");
    assertEquals("#0F1113", colors.get("editorBackground").getAsString());
    assertEquals("#0B0C0E", colors.get("background").getAsString());
    assertEquals("#16191C", colors.get("currentLine").getAsString());
    assertEquals("#262B30", colors.get("selection").getAsString());
    assertEquals("#0B0C0E", colors.get("border").getAsString());
    assertEquals("#0B0C0E", colors.get("borderContrast").getAsString());
    assertEquals("#0B0C0E", colors.get("borderButton").getAsString());
    assertEquals("#262B30", colors.get("borderButtonActive").getAsString());
    assertEquals("#0B0C0E", colors.get("borderTabs").getAsString());
    assertEquals("#0B0C0E", colors.get("borderTransparent").getAsString());
    assertEquals("#0B0C0E", colors.get("separator").getAsString());
    assertEquals("#C9CDD1", colors.get("foreground").getAsString());
    assertEquals("#8A939C", colors.get("focusBorder").getAsString());
    assertEquals("background", ui.getAsJsonObject("ui").get("Panel.background").getAsString());
    assertEquals(
        "background",
        ui.getAsJsonObject("ui").getAsJsonObject("MainToolbar").get("background").getAsString());
    assertEquals(
        "currentLine",
        ui.getAsJsonObject("ui")
            .getAsJsonObject("Editor")
            .get("lineHighlightBackground")
            .getAsString());

    Element scheme =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(getClass().getResourceAsStream("/theme/rainy-noir/vscode_rainy_noir.xml"))
            .getDocumentElement();
    assertEquals("Rainy Noir", scheme.getAttribute("name"));
    assertEquals("c9cdd1", optionValue(scheme, "TEXT", "FOREGROUND"));
    assertEquals("0f1113", optionValue(scheme, "TEXT", "BACKGROUND"));
    assertEquals("16191c", colorValue(scheme, "CARET_ROW_COLOR"));
    assertEquals("3e444a", colorValue(scheme, "LINE_NUMBERS_COLOR"));
    assertEquals("262b30", colorValue(scheme, "SELECTION_BACKGROUND"));
    assertEquals("1d2125", colorValue(scheme, "INDENT_GUIDE"));
    assertEquals("e6e8ea", optionValue(scheme, "DEFAULT_KEYWORD", "FOREGROUND"));
    assertEquals("1", optionValue(scheme, "DEFAULT_KEYWORD", "FONT_TYPE"));
    assertEquals("d8dce0", optionValue(scheme, "DEFAULT_CONSTANT", "FOREGROUND"));
    assertEquals("1", optionValue(scheme, "DEFAULT_CONSTANT", "FONT_TYPE"));
    assertEquals("DEFAULT_CONSTANT", baseAttributes(scheme, "DEFAULT_ENUM_CONSTANT"));
    assertEquals("", optionValue(scheme, "TEXT", "FONT_TYPE"));
    assertEquals("c9a66b", optionValue(scheme, "DEFAULT_FUNCTION_CALL", "FOREGROUND"));
    assertEquals("", optionValue(scheme, "DEFAULT_FUNCTION_CALL", "FONT_TYPE"));
    assertEquals("aeb4ba", optionValue(scheme, "DEFAULT_PARAMETER", "FOREGROUND"));
    assertEquals("2", optionValue(scheme, "DEFAULT_PARAMETER", "FONT_TYPE"));
    assertEquals("a9b4be", optionValue(scheme, "DEFAULT_CLASS_NAME", "FOREGROUND"));
    assertEquals("", optionValue(scheme, "DEFAULT_CLASS_NAME", "FONT_TYPE"));
    assertEquals("DEFAULT_FUNCTION_CALL", baseAttributes(scheme, "DEFAULT_FUNCTION_DECLARATION"));
    assertEquals("8fa6bc", optionValue(scheme, "DEFAULT_NUMBER", "FOREGROUND"));
    assertEquals("", optionValue(scheme, "DEFAULT_NUMBER", "FONT_TYPE"));
    assertEquals("8e9aa6", optionValue(scheme, "DEFAULT_STRING", "FOREGROUND"));
    assertEquals("", optionValue(scheme, "DEFAULT_STRING", "FONT_TYPE"));
    assertEquals("7a838c", optionValue(scheme, "DEFAULT_METADATA", "FOREGROUND"));
    assertEquals("2", optionValue(scheme, "DEFAULT_METADATA", "FONT_TYPE"));
    assertEquals("5e666e", optionValue(scheme, "DEFAULT_LINE_COMMENT", "FOREGROUND"));
    assertEquals("2", optionValue(scheme, "DEFAULT_LINE_COMMENT", "FONT_TYPE"));
    assertEquals("a8946a", optionValue(scheme, "WARNING_ATTRIBUTES", "EFFECT_COLOR"));
    assertEquals("2", optionValue(scheme, "WARNING_ATTRIBUTES", "EFFECT_TYPE"));
    assertEquals("d05c5a", optionValue(scheme, "ERRORS_ATTRIBUTES", "EFFECT_COLOR"));
    assertEquals("2", optionValue(scheme, "ERRORS_ATTRIBUTES", "EFFECT_TYPE"));
    for (String attribute :
        List.of(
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
            "XML_TAG")) {
      assertFalse(
          attribute + " overrides syntax backgrounds", hasChild(scheme, attribute, "BACKGROUND"));
    }

    for (String token :
        List.of(
            "E6E8EA", "D8DCE0", "C9CDD1", "AEB4BA", "A9B4BE", "C9A66B", "8FA6BC", "8E9AA6",
            "7A838C", "A8946A", "D05C5A")) {
      assertContrast(token, "0F1113", 4.5);
    }
    assertContrast("5E666E", "0F1113", 3.0);
    assertEquals(
        "keywords/functions/strings/comments/text need distinct grayscale luminances",
        5,
        Set.of(
                luminance(Integer.parseInt("E6E8EA", 16)),
                luminance(Integer.parseInt("C9A66B", 16)),
                luminance(Integer.parseInt("8E9AA6", 16)),
                luminance(Integer.parseInt("5E666E", 16)),
                luminance(Integer.parseInt("C9CDD1", 16)))
            .size());
    assertTrue(
        luminance(Integer.parseInt("E6E8EA", 16)) > luminance(Integer.parseInt("C9CDD1", 16)));
    assertTrue(
        luminance(Integer.parseInt("C9CDD1", 16)) > luminance(Integer.parseInt("C9A66B", 16)));
    assertTrue(
        luminance(Integer.parseInt("C9A66B", 16)) > luminance(Integer.parseInt("8E9AA6", 16)));
    assertTrue(
        luminance(Integer.parseInt("8E9AA6", 16)) > luminance(Integer.parseInt("5E666E", 16)));
  }

  public void testChristmasThemeHasRegisteredPresetColorsAndSyntaxPalette() throws Exception {
    String plugin = resource("/META-INF/plugin.xml");
    assertTrue(plugin.contains("<bundledColorScheme id=\"Christmas Night\""));
    assertTrue(plugin.contains("vscode_christmas_night_islands.theme.json"));

    JsonObject ui =
        JsonParser.parseString(
                resource("/theme/christmas/vscode_christmas_night_islands.theme.json"))
            .getAsJsonObject();
    JsonObject uiColors = ui.getAsJsonObject("colors");
    assertEquals("#0E1A15", uiColors.get("editorBackground").getAsString());
    assertEquals("#0A140F", uiColors.get("background").getAsString());
    assertEquals("#1F3A2C", uiColors.get("selection").getAsString());
    assertEquals("#0A140F", uiColors.get("border").getAsString());
    assertEquals("#0A140F", uiColors.get("borderContrast").getAsString());
    assertEquals("#142319", uiColors.get("borderButton").getAsString());
    assertEquals("#31513D", uiColors.get("borderButtonActive").getAsString());
    assertEquals("#0A140F", uiColors.get("borderTabs").getAsString());
    assertEquals("#0A140F", uiColors.get("borderTransparent").getAsString());
    assertEquals("#0A140F", uiColors.get("separator").getAsString());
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

  private static String colorValue(Element root, String optionName) {
    NodeList options = root.getElementsByTagName("colors");
    if (options.getLength() == 0) return "";
    NodeList colors = ((Element) options.item(0)).getElementsByTagName("option");
    for (int i = 0; i < colors.getLength(); i++) {
      Element option = (Element) colors.item(i);
      if (optionName.equals(option.getAttribute("name"))) return option.getAttribute("value");
    }
    return "";
  }

  private static String baseAttributes(Element root, String optionName) {
    NodeList options = root.getElementsByTagName("option");
    for (int i = 0; i < options.getLength(); i++) {
      Element option = (Element) options.item(i);
      if (optionName.equals(option.getAttribute("name")))
        return option.getAttribute("baseAttributes");
    }
    return "";
  }

  private static boolean hasChild(Element root, String optionName, String childName) {
    NodeList options = root.getElementsByTagName("option");
    for (int i = 0; i < options.getLength(); i++) {
      Element option = (Element) options.item(i);
      if (!optionName.equals(option.getAttribute("name"))) continue;
      NodeList children = option.getElementsByTagName("option");
      for (int j = 0; j < children.getLength(); j++) {
        if (childName.equals(((Element) children.item(j)).getAttribute("name"))) return true;
      }
    }
    return false;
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
    for (String theme :
        List.of("black", "christmas_night", "rainy_noir", "neon_overdrive")) {
      String directory =
          theme.equals("christmas_night")
              ? "christmas"
              : theme.equals("neon_overdrive") ? "neon-overdrive" : theme.replace('_', '-');
      String name = theme;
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
          colors
              .get(colors.has("editorBackground") ? "editorBackground" : "background")
              .getAsString()
              .substring(1);
      String schemePath = "/theme/" + directory + "/vscode_" + name + ".xml";
      try (InputStream input = getClass().getResourceAsStream(schemePath)) {
        assertNotNull(schemePath, input);
        Element root =
            DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(input)
                .getDocumentElement();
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
