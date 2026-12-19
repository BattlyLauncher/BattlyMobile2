package net.kdt.pojavlaunch.presencex;

import org.junit.Test;
import org.w3c.dom.NodeList;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import static org.junit.Assert.*;

public class PresenceXTranslationsTest {
    @Test public void everySupportedLanguageHasCompletePresenceXCopy() throws Exception {
        File root = new File("src/main/res");
        if (!root.isDirectory()) root = new File("app_pojavlauncher/src/main/res");
        Set<String> expected = keys(new File(root, "values/presencex_strings.xml"));
        assertTrue(expected.contains("presencex_intro_body"));
        assertTrue(expected.contains("presencex_unlink_confirm"));
        assertFalse(expected.contains("presencex_name"));
        File[] directories = root.listFiles(File::isDirectory);
        assertNotNull(directories);
        for (File directory : directories) {
            String name = directory.getName();
            if (!name.startsWith("values") || name.contains("lol") || name.equals("values-rpr")) continue;
            if (!new File(directory, "strings.xml").isFile()) continue;
            File strings = new File(directory, "presencex_strings.xml");
            assertTrue("Missing " + strings, strings.isFile());
            assertEquals(strings.toString(), expected, keys(strings));
        }
    }

    private Set<String> keys(File file) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        NodeList strings = factory.newDocumentBuilder().parse(file).getElementsByTagName("string");
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < strings.getLength(); i++) {
            org.w3c.dom.Node translatable = strings.item(i).getAttributes().getNamedItem("translatable");
            if (translatable != null && "false".equals(translatable.getNodeValue())) continue;
            String key = strings.item(i).getAttributes().getNamedItem("name").getNodeValue();
            assertTrue("Duplicate " + key + " in " + file, keys.add(key));
            String text = strings.item(i).getTextContent();
            assertFalse(file + ": " + key, text.trim().isEmpty());
            assertFalse("Invalid character in " + file, text.contains("\uFFFD"));
        }
        return keys;
    }
}
