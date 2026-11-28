package com.gpstracker.app.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdatePolicyTest {

    private static final String URL = "https://github.com/FAHAS434/gps-tracker/releases/latest/download/gps-tracker.apk";

    @Test
    public void newerVersionIsProposed() {
        assertTrue(UpdatePolicy.shouldPropose(3, 4, URL, 0));
    }

    @Test
    public void sameOrOlderIsNot() {
        assertFalse(UpdatePolicy.shouldPropose(4, 4, URL, 0));
        assertFalse(UpdatePolicy.shouldPropose(5, 4, URL, 0));
        assertFalse(UpdatePolicy.shouldPropose(1, 0, "", 0));   // serveur : rien à proposer
    }

    @Test
    public void ignoredVersionIsNotProposedAgainButNextOneIs() {
        assertFalse(UpdatePolicy.shouldPropose(3, 4, URL, 4));
        assertTrue(UpdatePolicy.shouldPropose(3, 5, URL, 4));
    }

    @Test
    public void onlyHttpsLinks() {
        assertFalse(UpdatePolicy.shouldPropose(3, 4, "http://exemple.ma/app.apk", 0));
        assertFalse(UpdatePolicy.shouldPropose(3, 4, null, 0));
    }
}
