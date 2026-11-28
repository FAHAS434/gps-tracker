package com.gpstracker.app.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.gpstracker.app.api.AdminApi;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.AuthApi;
import com.gpstracker.app.api.model.ClientSaveRequest;
import com.gpstracker.app.api.model.FleetVehicle;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleSaveRequest;

import java.util.List;

import okhttp3.OkHttpClient;
import org.junit.Test;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Écrans de l'espace admin : le VRAI client Retrofit + la démo "Admin démo" / "Client démo". */
public class DemoAdminRetrofitTest {

    private static Retrofit retrofit(boolean admin) {
        return new Retrofit.Builder()
                .baseUrl(DemoInterceptor.BASE_URL)
                .client(new OkHttpClient.Builder().addInterceptor(new DemoInterceptor(admin)).build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }

    @Test
    public void adminScreensWorkWithAdminDemo() throws Exception {
        DemoInterceptor.reset();
        Retrofit r = retrofit(true);
        AdminApi admin = r.create(AdminApi.class);
        assertEquals("admin", r.create(AuthApi.class).me().execute().body().role);

        List<UserResponse> clients = admin.clients("client").execute().body();
        assertEquals(2, clients.size());
        assertEquals("+212 600 000 001", clients.get(0).phone);

        UserResponse karim = admin.createClient(new ClientSaveRequest("Karim", "karim@test.ma",
                "0612345678", "Secret123", true)).execute().body();
        assertEquals("0612345678", karim.phone);
        UserResponse edited = admin.updateClient(karim.id, new ClientSaveRequest("Karim B.", "karim@test.ma",
                null, null, false)).execute().body();
        assertEquals("Karim B.", edited.name);

        Vehicle v = admin.createVehicle(new VehicleSaveRequest("Dacia Duster", "Dacia", "Duster", "777-H-6",
                "490154203237518", karim.id, 90)).execute().body();
        assertEquals("Duster", v.model);
        assertEquals(Integer.valueOf(90), v.speedLimitKmh);
        Response<Vehicle> duplicate = admin.createVehicle(new VehicleSaveRequest("X", "X", null, "777-H-6",
                "490154203237518", karim.id, null)).execute();
        assertEquals(409, duplicate.code());
        assertTrue(ApiErrors.detail(duplicate).contains("déjà utilisé"));

        List<FleetVehicle> fleet = admin.fleet().execute().body();
        assertEquals(5, fleet.size());   // 4 véhicules de la démo + le nouveau
        int never = 0;
        for (FleetVehicle f : fleet) {
            assertNotNull(f.ownerName);
            if ("no_position".equals(f.status)) {
                never++;
            } else {
                assertNotNull(f.latitude);
            }
        }
        assertEquals(1, never);
        assertNotNull(admin.requests("pending").execute().body());
    }

    @Test
    public void clientDemoIsRefusedOnAdminRoutes() throws Exception {
        DemoInterceptor.reset();
        AdminApi admin = retrofit(false).create(AdminApi.class);
        assertEquals(403, admin.clients("client").execute().code());
        assertEquals(403, admin.createVehicle(new VehicleSaveRequest("X", "X", null, "1", "1", 1, null)).execute().code());
        assertEquals(403, admin.markRequestDone(1).execute().code());
        // GET /vehicle-requests n'est PAS réservé à l'admin : le client voit SES demandes (aucune ici)
        assertEquals(0, admin.requests(null).execute().body().size());
    }
}
