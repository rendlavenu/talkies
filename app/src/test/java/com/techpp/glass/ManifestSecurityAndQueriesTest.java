package com.techpp.glass;

import org.junit.Before;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Validates AndroidManifest.xml configuration to prevent regression of:
 * 1. TargetSDK 35 <queries> visibility for Katniss (Google Voice Search).
 * 2. Hardware ALL_APPS and HOME intent filters for HomeActivity.
 * 3. AccessibilityService declaration and permissions for SleepService.
 */
public class ManifestSecurityAndQueriesTest {

    private Document doc;

    private static File findManifest() {
        File f1 = new File("src/main/AndroidManifest.xml");
        if (f1.exists()) return f1;
        File f2 = new File("app/src/main/AndroidManifest.xml");
        if (f2.exists()) return f2;
        throw new IllegalStateException("Cannot find AndroidManifest.xml from working dir: " + new File(".").getAbsolutePath());
    }

    @Before
    public void setUp() throws Exception {
        File manifestFile = findManifest();
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        DocumentBuilder db = dbf.newDocumentBuilder();
        doc = db.parse(manifestFile);
        doc.getDocumentElement().normalize();
    }

    @Test
    public void testPackageQueriesContainKatnissAndVoiceSearch() {
        NodeList queriesList = doc.getElementsByTagName("queries");
        assertTrue("Manifest must declare a <queries> tag for Android 11+ package visibility", queriesList.getLength() > 0);
        Element queries = (Element) queriesList.item(0);

        // Check package query
        NodeList packages = queries.getElementsByTagName("package");
        boolean foundKatniss = false;
        for (int i = 0; i < packages.getLength(); i++) {
            Element p = (Element) packages.item(i);
            if ("com.google.android.katniss".equals(p.getAttribute("android:name"))) {
                foundKatniss = true;
                break;
            }
        }
        assertTrue("Queries must explicitly include com.google.android.katniss", foundKatniss);

        // Check intent actions
        NodeList intents = queries.getElementsByTagName("intent");
        Set<String> actions = new HashSet<>();
        for (int i = 0; i < intents.getLength(); i++) {
            Element intent = (Element) intents.item(i);
            NodeList actionList = intent.getElementsByTagName("action");
            for (int j = 0; j < actionList.getLength(); j++) {
                Element action = (Element) actionList.item(j);
                actions.add(action.getAttribute("android:name"));
            }
        }

        assertTrue("Queries must include GLOBAL_SEARCH", actions.contains("android.search.action.GLOBAL_SEARCH"));
        assertTrue("Queries must include WEB_SEARCH", actions.contains("android.speech.action.WEB_SEARCH"));
        assertTrue("Queries must include ASSIST", actions.contains("android.intent.action.ASSIST"));
    }

    @Test
    public void testHomeActivityDeclaresHomeAndAllAppsFilters() {
        NodeList activities = doc.getElementsByTagName("activity");
        Element homeActivity = null;
        for (int i = 0; i < activities.getLength(); i++) {
            Element a = (Element) activities.item(i);
            if (".HomeActivity".equals(a.getAttribute("android:name"))
                    || "com.techpp.glass.HomeActivity".equals(a.getAttribute("android:name"))) {
                homeActivity = a;
                break;
            }
        }
        assertNotNull("HomeActivity must be declared in AndroidManifest.xml", homeActivity);

        NodeList filters = homeActivity.getElementsByTagName("intent-filter");
        boolean hasHome = false;
        boolean hasAllApps = false;

        for (int i = 0; i < filters.getLength(); i++) {
            Element f = (Element) filters.item(i);
            NodeList actions = f.getElementsByTagName("action");
            NodeList categories = f.getElementsByTagName("category");

            boolean actionMain = false;
            boolean actionAllApps = false;
            for (int j = 0; j < actions.getLength(); j++) {
                String act = ((Element) actions.item(j)).getAttribute("android:name");
                if ("android.intent.action.MAIN".equals(act)) actionMain = true;
                if ("android.intent.action.ALL_APPS".equals(act)) actionAllApps = true;
            }

            boolean catHome = false;
            for (int k = 0; k < categories.getLength(); k++) {
                String cat = ((Element) categories.item(k)).getAttribute("android:name");
                if ("android.intent.category.HOME".equals(cat)) catHome = true;
            }

            if (actionMain && catHome) hasHome = true;
            if (actionAllApps) hasAllApps = true;
        }

        assertTrue("HomeActivity must have an intent-filter with ACTION_MAIN and CATEGORY_HOME", hasHome);
        assertTrue("HomeActivity must have an intent-filter with ACTION_ALL_APPS", hasAllApps);
    }

    @Test
    public void testSleepServiceDeclaredWithAccessibilityPermission() {
        NodeList services = doc.getElementsByTagName("service");
        Element sleepService = null;
        for (int i = 0; i < services.getLength(); i++) {
            Element s = (Element) services.item(i);
            if (".SleepService".equals(s.getAttribute("android:name"))
                    || "com.techpp.glass.SleepService".equals(s.getAttribute("android:name"))) {
                sleepService = s;
                break;
            }
        }
        assertNotNull("SleepService must be declared in AndroidManifest.xml", sleepService);
        assertEquals("SleepService must require android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                sleepService.getAttribute("android:permission"));
    }
}
