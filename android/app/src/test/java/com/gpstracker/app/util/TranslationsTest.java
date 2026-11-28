package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Vérifie que la traduction arabe est complète et cohérente avec le français.
 * (Les tests unitaires Gradle s'exécutent depuis le dossier app/.)
 */
public class TranslationsTest {

    private static final File FR = new File("src/main/res/values/strings.xml");
    private static final File AR = new File("src/main/res/values-ar/strings.xml");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");

    @Test
    public void everyFrenchStringIsTranslatedInArabic() throws Exception {
        Map<String, String> fr = strings(FR, true);
        Map<String, String> ar = strings(AR, false);
        List<String> missing = new ArrayList<>(fr.keySet());
        missing.removeAll(ar.keySet());
        assertTrue("Chaînes non traduites en arabe : " + missing, missing.isEmpty());
    }

    @Test
    public void noArabicStringWithoutFrenchOriginal() throws Exception {
        Map<String, String> fr = strings(FR, true);
        List<String> extra = new ArrayList<>(strings(AR, false).keySet());
        extra.removeAll(fr.keySet());
        assertTrue("Chaînes arabes inconnues en français : " + extra, extra.isEmpty());
    }

    @Test
    public void placeholdersAreTheSame() throws Exception {
        Map<String, String> fr = strings(FR, true);
        Map<String, String> ar = strings(AR, false);
        for (Map.Entry<String, String> e : fr.entrySet()) {
            if (ar.containsKey(e.getKey())) {
                assertEquals("Paramètres différents pour '" + e.getKey() + "'",
                        placeholders(e.getValue()), placeholders(ar.get(e.getKey())));
            }
        }
    }

    @Test
    public void pluralsHaveOtherAndArePresentInBothLanguages() throws Exception {
        Map<String, List<String>> fr = plurals(FR);
        Map<String, List<String>> ar = plurals(AR);
        assertEquals(fr.keySet(), ar.keySet());
        for (String name : fr.keySet()) {
            assertTrue(name + " (fr) sans 'other'", fr.get(name).contains("other"));
            assertTrue(name + " (ar) sans 'other'", ar.get(name).contains("other"));
            // L'arabe distingue 1, 2, 3-10, 11-99
            for (String q : new String[]{"one", "two", "few", "many"}) {
                assertTrue(name + " (ar) sans '" + q + "'", ar.get(name).contains(q));
            }
        }
    }

    private static Map<String, String> strings(File file, boolean skipUntranslatable) throws Exception {
        NodeList nodes = parse(file).getElementsByTagName("string");
        Map<String, String> result = new TreeMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            if (skipUntranslatable && "false".equals(el.getAttribute("translatable"))) {
                continue;
            }
            result.put(el.getAttribute("name"), el.getTextContent());
        }
        return result;
    }

    private static Map<String, List<String>> plurals(File file) throws Exception {
        NodeList nodes = parse(file).getElementsByTagName("plurals");
        Map<String, List<String>> result = new TreeMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            NodeList items = el.getElementsByTagName("item");
            List<String> quantities = new ArrayList<>();
            for (int j = 0; j < items.getLength(); j++) {
                quantities.add(((Element) items.item(j)).getAttribute("quantity"));
            }
            result.put(el.getAttribute("name"), quantities);
        }
        return result;
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            found.add(m.group());
        }
        found.sort(null);
        return found;
    }

    private static Document parse(File file) throws Exception {
        assertTrue("Fichier introuvable : " + file.getAbsolutePath(), file.exists());
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
    }
}
