package com.gpstracker.app.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.AuthApi;
import com.gpstracker.app.api.VehicleApi;
import com.gpstracker.app.api.model.AlertItem;
import com.gpstracker.app.api.model.EngineStatus;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleHistory;
import com.gpstracker.app.api.model.VehiclePosition;
import com.gpstracker.app.api.model.Zone;
import com.gpstracker.app.api.model.ZoneCreateRequest;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import okhttp3.OkHttpClient;
import org.junit.Test;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Le VRAI client Retrofit de l'app + DemoInterceptor : vérifie que les réponses
 * de la démo se transforment bien en objets Java de l'app (comme à l'écran).
 */
public class DemoRetrofitTest {

    private final Retrofit retrofit = new Retrofit.Builder()
            .baseUrl(DemoInterceptor.BASE_URL)
            .client(new OkHttpClient.Builder().addInterceptor(new DemoInterceptor()).build())
            .addConverterFactory(GsonConverterFactory.create())
            .build();
    private final VehicleApi api = retrofit.create(VehicleApi.class);

    @Test
    public void screensGetUsableData() throws Exception {
        DemoInterceptor.reset();
        UserResponse me = retrofit.create(AuthApi.class).me().execute().body();
        assertEquals("Client démo", me.name);

        List<Vehicle> vehicles = api.list().execute().body();
        assertEquals(3, vehicles.size());
        assertEquals("Dacia Logan", vehicles.get(0).name);

        VehiclePosition pos = api.position(1).execute().body();
        assertNotNull(pos.timestamp);
        assertTrue(pos.simulated);

        String today = LocalDate.now(ZoneId.of("Africa/Casablanca")).toString();
        VehicleHistory history = api.history(2, today).execute().body();
        assertEquals(history.count, history.positions.size());
        assertTrue(history.count >= 1);

        List<AlertItem> alerts = api.alerts(100).execute().body();
        assertNotNull(alerts);
        for (AlertItem a : alerts) {
            assertNotNull(a.type);
            assertNotNull(a.vehicleName);
        }

        Zone zone = api.createZone(3, new ZoneCreateRequest("Atelier", 33.55, -7.6, 400)).execute().body();
        assertEquals(400, zone.radiusM);
        assertEquals(1, api.zones(3).execute().body().size());
        assertTrue(api.deleteZone(zone.id).execute().isSuccessful());

        EngineStatus engine = api.engineStatus(1).execute().body();
        assertFalse(engine.engineStopped);

        // Rapports : les réponses se lisent bien dans MileageReport / ReportRow
        com.gpstracker.app.api.model.MileageReport month =
                api.dailyReport(1, today.substring(0, 7)).execute().body();
        assertEquals(java.time.LocalDate.parse(today).getDayOfMonth(), month.days.size());
        assertNotNull(month.days.get(0).date);
        com.gpstracker.app.api.model.MileageReport year =
                api.monthlyReport(1, Integer.parseInt(today.substring(0, 4))).execute().body();
        assertEquals(java.time.LocalDate.parse(today).getMonthValue(), year.months.size());
        assertTrue(year.totalKm > 0);

        // Demande d'ajout de véhicule
        com.gpstracker.app.api.model.VehicleRequestItem req = api.createVehicleRequest(
                new com.gpstracker.app.api.model.VehicleRequestCreate("Dacia", "Duster", "777-H-6")).execute().body();
        assertEquals("pending", req.status);
        assertTrue(req.id > 0);
        assertEquals("777-H-6", api.vehicleRequests().execute().body().get(0).plate);
    }

    @Test
    public void errorsCarryReadableDetail() throws Exception {
        Response<?> share = api.share(1, new com.gpstracker.app.api.model.ShareRequest(1)).execute();
        assertEquals(409, share.code());
        assertEquals("Partage indisponible en mode démo", ApiErrors.detail(share));
    }
}
