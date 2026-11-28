package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ServerUrlTest {

    @Test
    public void addsHttpsAndTrailingSlash() {
        assertEquals("https://gps-tracker-api.onrender.com/", ServerUrl.normalize("gps-tracker-api.onrender.com"));
        assertEquals("https://gps-tracker-api.onrender.com/", ServerUrl.normalize("  https://GPS-Tracker-API.onrender.com  "));
    }

    @Test
    public void keepsHttpPortAndPath() {
        assertEquals("http://192.168.1.20:8000/", ServerUrl.normalize("http://192.168.1.20:8000"));
        assertEquals("http://10.0.2.2:8000/", ServerUrl.normalize("http://10.0.2.2:8000/"));
        assertEquals("https://exemple.ma/api/", ServerUrl.normalize("https://exemple.ma/api"));
    }

    @Test
    public void rejectsInvalidUrls() {
        assertNull(ServerUrl.normalize(null));
        assertNull(ServerUrl.normalize(""));
        assertNull(ServerUrl.normalize("   "));
        assertNull(ServerUrl.normalize("http://"));
        assertNull(ServerUrl.normalize("ftp://exemple.ma"));
        assertNull(ServerUrl.normalize("exemple ma"));
        assertNull(ServerUrl.normalize("https://exemple.ma/?x=1"));
        assertNull(ServerUrl.normalize("https://user:pass@exemple.ma"));
    }

    @Test
    public void defaultApiConfigUrlIsValid() {
        String url = com.gpstracker.app.config.ApiConfig.BASE_URL;
        assertEquals(url, ServerUrl.normalize(url));
    }
}
