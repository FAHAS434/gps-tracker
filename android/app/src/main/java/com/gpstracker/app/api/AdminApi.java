package com.gpstracker.app.api;

import com.gpstracker.app.api.model.ClientSaveRequest;
import com.gpstracker.app.api.model.FleetVehicle;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleRequestItem;
import com.gpstracker.app.api.model.VehicleSaveRequest;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Routes réservées aux admins (le serveur répond 403 à un client). */
public interface AdminApi {

    @GET("users")
    Call<List<UserResponse>> clients(@Query("role") String role);

    @POST("users")
    Call<UserResponse> createClient(@Body ClientSaveRequest request);

    @PATCH("users/{id}")
    Call<UserResponse> updateClient(@Path("id") int userId, @Body ClientSaveRequest request);

    @POST("vehicles")
    Call<Vehicle> createVehicle(@Body VehicleSaveRequest request);

    @PATCH("vehicles/{id}")
    Call<Vehicle> updateVehicle(@Path("id") int vehicleId, @Body VehicleSaveRequest request);

    /** status : "pending", "done" ou null (toutes). */
    @GET("vehicle-requests")
    Call<List<VehicleRequestItem>> requests(@Query("status") String status);

    @POST("vehicle-requests/{id}/done")
    Call<VehicleRequestItem> markRequestDone(@Path("id") int requestId);

    /** Dernière position de tous les véhicules (vérifier qu'un boîtier émet). */
    @GET("fleet/positions")
    Call<List<FleetVehicle>> fleet();
}
