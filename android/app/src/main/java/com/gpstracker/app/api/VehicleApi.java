package com.gpstracker.app.api;

import com.gpstracker.app.api.model.AlertItem;
import com.gpstracker.app.api.model.DayTrips;
import com.gpstracker.app.api.model.DeviceTokenRequest;
import com.gpstracker.app.api.model.GuardStatus;
import com.gpstracker.app.api.model.GuardSwitch;
import com.gpstracker.app.api.model.FuelSettings;
import com.gpstracker.app.api.model.ListenInfo;
import com.gpstracker.app.api.model.ListenRequest;
import com.gpstracker.app.api.model.Mileage;
import com.gpstracker.app.api.model.SpeedDay;
import com.gpstracker.app.api.model.EngineCommand;
import com.gpstracker.app.api.model.EngineStatus;
import com.gpstracker.app.api.model.MarkReadRequest;
import com.gpstracker.app.api.model.MileageReport;
import com.gpstracker.app.api.model.ShareLinkResponse;
import com.gpstracker.app.api.model.ShareRequest;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleHistory;
import com.gpstracker.app.api.model.VehiclePosition;
import com.gpstracker.app.api.model.VehicleStatus;
import com.gpstracker.app.api.model.VehicleRequestCreate;
import com.gpstracker.app.api.model.VehicleRequestItem;
import com.gpstracker.app.api.model.Zone;
import com.gpstracker.app.api.model.ZoneCreateRequest;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.PUT;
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

    /** Panneaux "Maintenant" (adresse, contact, arrêt) et "Boîtier". */
    @GET("vehicles/{id}/status")
    Call<VehicleStatus> status(@Path("id") int vehicleId);

    /** Résumé du jour + trajets (départ -> arrivée). date au format YYYY-MM-DD. */
    @GET("vehicles/{id}/trips")
    Call<DayTrips> trips(@Path("id") int vehicleId, @Query("date") String date);

    // ---------- Écoute à distance ----------

    @GET("vehicles/{id}/listen")
    Call<ListenInfo> listenInfo(@Path("id") int vehicleId);

    @POST("vehicles/{id}/listen")
    Call<ListenInfo.ListenCommand> listen(@Path("id") int vehicleId, @Body ListenRequest request);

    // ---------- Vitesse, bilan, consommation ----------

    @GET("vehicles/{id}/speed")
    Call<SpeedDay> speed(@Path("id") int vehicleId, @Query("date") String date);

    @GET("vehicles/{id}/mileage")
    Call<Mileage> mileage(@Path("id") int vehicleId);

    @PUT("vehicles/{id}/fuel")
    Call<Vehicle> setFuel(@Path("id") int vehicleId, @Body FuelSettings settings);

    // ---------- Mode Garde (anti-vol) ----------

    @GET("vehicles/{id}/guard")
    Call<GuardStatus> guard(@Path("id") int vehicleId);

    @POST("vehicles/{id}/guard")
    Call<GuardStatus> setGuard(@Path("id") int vehicleId, @Body GuardSwitch body);

    /** Option : le boîtier envoie aussi un SMS d'alarme si le contact s'allume. */
    @POST("vehicles/{id}/guard/sms-alarm")
    Call<GuardStatus> setSmsAlarm(@Path("id") int vehicleId, @Body GuardSwitch body);

    // ---------- Notifications push : téléphone ----------

    @POST("devices")
    Call<Void> registerDevice(@Body DeviceTokenRequest body);

    /** Token passé à la main : appelé juste avant la déconnexion (le token est ensuite effacé). */
    @POST("devices/unregister")
    Call<Void> unregisterDevice(@Header("Authorization") String authorization, @Body DeviceTokenRequest body);

    // ---------- Alertes ----------

    /** Alertes des véhicules de l'utilisateur, les plus récentes d'abord. */
    @GET("alerts")
    Call<List<AlertItem>> alerts(@Query("limit") int limit);

    @POST("alerts/mark-read")
    Call<Void> markAlertsRead(@Body MarkReadRequest request);

    // ---------- Zones (géofencing) ----------

    @GET("vehicles/{id}/zones")
    Call<List<Zone>> zones(@Path("id") int vehicleId);

    @POST("vehicles/{id}/zones")
    Call<Zone> createZone(@Path("id") int vehicleId, @Body ZoneCreateRequest request);

    @DELETE("zones/{id}")
    Call<Void> deleteZone(@Path("id") int zoneId);

    // ---------- Coupure moteur ----------

    @GET("vehicles/{id}/engine-commands")
    Call<EngineStatus> engineStatus(@Path("id") int vehicleId);

    @POST("vehicles/{id}/engine-stop")
    Call<EngineCommand> engineStop(@Path("id") int vehicleId);

    @POST("vehicles/{id}/engine-resume")
    Call<EngineCommand> engineResume(@Path("id") int vehicleId);

    // ---------- Partage de position ----------

    @POST("vehicles/{id}/share")
    Call<ShareLinkResponse> share(@Path("id") int vehicleId, @Body ShareRequest request);

    // ---------- Rapports de kilométrage ----------

    /** month au format YYYY-MM : une ligne par jour. */
    @GET("vehicles/{id}/reports/daily")
    Call<MileageReport> dailyReport(@Path("id") int vehicleId, @Query("month") String month);

    /** Une ligne par mois de l'année. */
    @GET("vehicles/{id}/reports/monthly")
    Call<MileageReport> monthlyReport(@Path("id") int vehicleId, @Query("year") int year);

    // ---------- Demandes d'ajout de véhicule ----------

    @POST("vehicle-requests")
    Call<VehicleRequestItem> createVehicleRequest(@Body VehicleRequestCreate request);

    @GET("vehicle-requests")
    Call<List<VehicleRequestItem>> vehicleRequests();
}
