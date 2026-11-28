package com.gpstracker.app.api;

import com.gpstracker.app.api.model.AlertItem;
import com.gpstracker.app.api.model.MarkReadRequest;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleHistory;
import com.gpstracker.app.api.model.VehiclePosition;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Routes véhicules de l'API (le token est ajouté par ApiClient). */
public interface VehicleApi {

    /** Admin : tous les véhicules. Client : uniquement les siens. */
    @GET("vehicles")
    Call<List<Vehicle>> list();

    @GET("vehicles/{id}/position")
    Call<VehiclePosition> position(@Path("id") int vehicleId);

    /** date au format YYYY-MM-DD. */
    @GET("vehicles/{id}/history")
    Call<VehicleHistory> history(@Path("id") int vehicleId, @Query("date") String date);

    // ---------- Alertes ----------

    /** Alertes des véhicules de l'utilisateur, les plus récentes d'abord. */
    @GET("alerts")
    Call<List<AlertItem>> alerts(@Query("limit") int limit);

    @POST("alerts/mark-read")
    Call<Void> markAlertsRead(@Body MarkReadRequest request);
}
