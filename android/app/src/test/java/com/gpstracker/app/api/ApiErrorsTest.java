package com.gpstracker.app.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ApiErrorsTest {

    @Test
    public void readsDetailText() {
        assertEquals("Véhicule en mouvement (42 km/h)",
                ApiErrors.detailFromJson("{\"detail\":\"Véhicule en mouvement (42 km/h)\"}"));
    }

    @Test
    public void ignoresOtherFormats() {
        assertNull(ApiErrors.detailFromJson("{\"detail\":[{\"msg\":\"x\"}]}")); // erreurs 422
        assertNull(ApiErrors.detailFromJson("<html>502</html>"));
        assertNull(ApiErrors.detailFromJson("[]"));
        assertNull(ApiErrors.detailFromJson(""));
        assertNull(ApiErrors.detailFromJson(null));
    }
}
