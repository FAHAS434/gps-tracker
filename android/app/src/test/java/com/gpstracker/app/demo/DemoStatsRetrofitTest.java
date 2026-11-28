package com.gpstracker.app.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.gpstracker.app.api.AdminApi;
import com.gpstracker.app.api.VehicleApi;
import com.gpstracker.app.api.model.FuelSettings;
import com.gpstracker.app.api.model.ListenInfo;
import com.gpstracker.app.api.model.ListenRequest;
import com.gpstracker.app.api.model.Mileage;
import com.gpstracker.app.api.model.MileageReport;
import com.gpstracker.app.api.model.SpeedDay;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleSaveRequest;

import java.time.LocalDate;
import java.time.ZoneId;

import okhttp3.OkHttpClient;
import org.junit.Test;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Écoute, vitesse, bilan et consommation : le vrai client Retrofit sur le serveur de démo. */
public class DemoStatsRetrofitTest {

    private static Retrofit retrofit(boolean admin) {
        return new Retrofit.Builder()
                .baseUrl(DemoInterceptor.BASE_URL)
                .client(new OkHttpClient.Builder().addInterceptor(new DemoInterceptor(admin)).build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }

    @Test
    public void listenNeedsConsentOnceAndIsLogged() throws Exception {
        DemoInterceptor.reset();
        VehicleApi api = retrofit(false).create(VehicleApi.class);
        ListenInfo info = api.listenInfo(1).execute().body();
        assertTrue(info.allowed);
        assertFalse(info.consentGiven);
        assertTrue(info.consentText.contains("09-08"));
        assertEquals("+212 600 000 001", info.phone);
        // Kangoo : boîtier sans écoute -> bouton masqué
        assertFalse(api.listenInfo(2).execute().body().allowed);
        assertEquals(409, api.listen(2, new ListenRequest(true, null)).execute().code());

        assertEquals(428, api.listen(1, new ListenRequest(false, null)).execute().code());
        ListenInfo.ListenCommand cmd = api.listen(1, new ListenRequest(true, null)).execute().body();
        assertEquals("simulated", cmd.status);
        assertEquals(200, api.listen(1, new ListenRequest(false, null)).execute().code()); // consentement mémorisé
        info = api.listenInfo(1).execute().body();
        assertTrue(info.consentGiven);
        assertEquals(2, info.commands.size());
    }

    @Test
    public void adminCannotListenButCanEnableIt() throws Exception {
        DemoInterceptor.reset();
        Retrofit r = retrofit(true);
        VehicleApi api = r.create(VehicleApi.class);
        assertFalse(api.listenInfo(1).execute().body().allowed);
        assertEquals(403, api.listen(1, new ListenRequest(true, null)).execute().code());
        Vehicle v = r.create(AdminApi.class).updateVehicle(2, new VehicleSaveRequest("Renault Kangoo", "Renault",
                "Kangoo", "23456-B-1", "DEMO000000000002", 1, 80, true)).execute().body();
        assertTrue(v.supportsListen);
    }

    @Test
    public void speedChartAndOverspeeds() throws Exception {
        DemoInterceptor.reset();
        VehicleApi api = retrofit(false).create(VehicleApi.class);
        String today = LocalDate.now(ZoneId.of("Africa/Casablanca")).toString();
        SpeedDay day = api.speed(1, today).execute().body();
        assertNotNull(day);
        assertEquals(Integer.valueOf(50), day.speedLimitKmh);
        assertTrue(day.points.size() <= 720);
        for (SpeedDay.Overspeed o : day.overspeeds) {
            assertTrue(o.maxSpeedKmh > 50);
            assertTrue(o.durationMinutes >= 1);
        }
        // Une journée passée complète : des dépassements (boulevards / autoroute à plus de 50)
        String past = LocalDate.now(ZoneId.of("Africa/Casablanca")).minusDays(3).toString();
        SpeedDay full = api.speed(1, past).execute().body();
        assertEquals(720, full.points.size());
        assertTrue(full.maxSpeedKmh > 50);
        assertFalse(full.overspeeds.isEmpty());
        assertNull(api.speed(3, past).execute().body().speedLimitKmh); // 208 : pas de limite
        assertTrue(api.speed(3, past).execute().body().overspeeds.isEmpty());
    }

    @Test
    public void mileageAndFuel() throws Exception {
        DemoInterceptor.reset();
        VehicleApi api = retrofit(false).create(VehicleApi.class);
        Mileage m = api.mileage(1).execute().body();
        assertEquals(3, m.periods.size());
        assertEquals("day", m.periods.get(0).period);
        Mileage.Period month = m.periods.get(2);
        assertTrue(month.distanceKm >= m.periods.get(1).distanceKm);
        assertEquals(Math.round(month.distanceKm * 6.5 / 100 * 13.2 * 100) / 100.0, month.fuelCostDh, 0.011);

        // 208 : consommation non réglée, puis réglée
        assertNull(api.mileage(3).execute().body().periods.get(2).fuelLiters);
        Vehicle v = api.setFuel(3, new FuelSettings(5.5, 12.9)).execute().body();
        assertEquals(5.5, v.fuelConsumptionL100, 1e-9);
        assertNotNull(api.mileage(3).execute().body().periods.get(2).fuelLiters);
        assertEquals(422, api.setFuel(3, new FuelSettings(0.5, null)).execute().code());

        String month1 = LocalDate.now(ZoneId.of("Africa/Casablanca")).toString().substring(0, 7);
        MileageReport report = api.dailyReport(1, month1).execute().body();
        assertNotNull(report.totalFuelCostDh);
        assertNotNull(report.days.get(0).fuelLiters);
    }
}
