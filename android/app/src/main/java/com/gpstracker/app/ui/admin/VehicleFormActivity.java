package com.gpstracker.app.ui.admin;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;

import com.google.android.material.textfield.TextInputEditText;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.VehicleRequestItem;
import com.gpstracker.app.api.model.VehicleSaveRequest;
import com.gpstracker.app.util.AdminInput;
import com.gpstracker.app.util.ImeiParser;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin : créer ou modifier un véhicule (marque, modèle, immatriculation, IMEI,
 * limite de vitesse, client). L'IMEI se scanne avec la caméra ou se tape à la main.
 */
public class VehicleFormActivity extends AdminBaseActivity {

    static final String EXTRA_VEHICLE_ID = "vehicle_id";
    static final String EXTRA_BRAND = "brand";
    static final String EXTRA_MODEL = "model";
    static final String EXTRA_PLATE = "plate";
    static final String EXTRA_IMEI = "imei";
    static final String EXTRA_USER_ID = "user_id";
    static final String EXTRA_LIMIT = "limit";
    static final String EXTRA_LISTEN = "supports_listen";
    static final String EXTRA_REQUEST_ID = "request_id";

    private int vehicleId;      // -1 = création
    private int requestId;      // demande client à marquer "traitée" après création (-1 = aucune)
    private int wantedUserId;
    private TextInputEditText brand;
    private TextInputEditText model;
    private TextInputEditText plate;
    private TextInputEditText imei;
    private TextInputEditText limit;
    private Spinner clientSpinner;
    private TextView errorText;
    private android.widget.CheckBox listenCheck;
    private Button saveButton;
    private ProgressBar progress;
    private final List<UserResponse> clients = new ArrayList<>();

    /** Scanner (bibliothèque ZXing : demande elle-même l'autorisation caméra). */
    private final ActivityResultLauncher<ScanOptions> scanner =
            registerForActivityResult(new ScanContract(), result -> onScanned(result.getContents()));

    /** Modifier un véhicule existant. */
    static Intent editIntent(Context context, Vehicle v) {
        Intent i = new Intent(context, VehicleFormActivity.class);
        i.putExtra(EXTRA_VEHICLE_ID, v.id);
        // anciens véhicules sans marque/modèle : le nom va dans "marque"
        i.putExtra(EXTRA_BRAND, v.brand != null ? v.brand : v.name);
        i.putExtra(EXTRA_MODEL, v.model);
        i.putExtra(EXTRA_PLATE, v.plate);
        i.putExtra(EXTRA_IMEI, v.imei);
        i.putExtra(EXTRA_USER_ID, v.userId);
        if (v.speedLimitKmh != null) {
            i.putExtra(EXTRA_LIMIT, v.speedLimitKmh);
        }
        i.putExtra(EXTRA_LISTEN, v.supportsListen);
        return i;
    }

    /** Créer le véhicule demandé par un client (formulaire pré-rempli). */
    static Intent fromRequest(Context context, VehicleRequestItem r) {
        Intent i = new Intent(context, VehicleFormActivity.class);
        i.putExtra(EXTRA_BRAND, r.brand);
        i.putExtra(EXTRA_MODEL, r.model);
        i.putExtra(EXTRA_PLATE, r.plate);
        i.putExtra(EXTRA_USER_ID, r.userId);
        i.putExtra(EXTRA_REQUEST_ID, r.id);
        return i;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vehicle_form);
        vehicleId = getIntent().getIntExtra(EXTRA_VEHICLE_ID, -1);
        requestId = getIntent().getIntExtra(EXTRA_REQUEST_ID, -1);
        wantedUserId = getIntent().getIntExtra(EXTRA_USER_ID, -1);
        setupAdminScreen(vehicleId < 0 ? R.string.admin_vehicle_new : R.string.admin_vehicle_edit);

        brand = findViewById(R.id.brandInput);
        model = findViewById(R.id.modelInput);
        plate = findViewById(R.id.plateInput);
        imei = findViewById(R.id.imeiInput);
        limit = findViewById(R.id.limitInput);
        listenCheck = findViewById(R.id.listenCheck);
        listenCheck.setChecked(getIntent().getBooleanExtra(EXTRA_LISTEN, false));
        clientSpinner = findViewById(R.id.clientSpinner);
        errorText = findViewById(R.id.errorText);
        saveButton = findViewById(R.id.saveButton);
        progress = findViewById(R.id.progress);

        brand.setText(getIntent().getStringExtra(EXTRA_BRAND));
        model.setText(getIntent().getStringExtra(EXTRA_MODEL));
        plate.setText(getIntent().getStringExtra(EXTRA_PLATE));
        imei.setText(getIntent().getStringExtra(EXTRA_IMEI));
        if (getIntent().hasExtra(EXTRA_LIMIT)) {
            limit.setText(String.valueOf(getIntent().getIntExtra(EXTRA_LIMIT, 0)));
        }

        findViewById(R.id.scanButton).setOnClickListener(v -> scan());
        saveButton.setOnClickListener(v -> save());
        loadClients();
    }

    private void scan() {
        ScanOptions options = new ScanOptions();
        options.setDesiredBarcodeFormats(ScanOptions.ALL_CODE_TYPES); // code-barres ET QR
        options.setPrompt(getString(R.string.admin_scan_prompt));
        options.setBeepEnabled(true);
        scanner.launch(options);
    }

    private void onScanned(String contents) {
        if (contents == null) {
            return; // scan annulé
        }
        String found = ImeiParser.extract(contents);
        if (found == null) {
            toast(getString(R.string.admin_scan_no_imei, contents));
            return;
        }
        imei.setText(found);
        if (found.matches("[0-9]{15}") && !ImeiParser.isValidImei(found)) {
            // lu, mais chiffre de contrôle faux : étiquette abîmée ? à vérifier
            imei.setError(getString(R.string.admin_scan_check_digit));
        } else {
            toast(getString(R.string.admin_scan_ok, found));
        }
    }

    private void loadClients() {
        progress.setVisibility(View.VISIBLE);
        ApiClient.admin(this).clients("client").enqueue(new Callback<List<UserResponse>>() {
            @Override
            public void onResponse(@NonNull Call<List<UserResponse>> call, @NonNull Response<List<UserResponse>> response) {
                progress.setVisibility(View.GONE);
                if (!response.isSuccessful() || response.body() == null) {
                    showError(getString(R.string.error_server, response.code()));
                    return;
                }
                clients.clear();
                clients.addAll(response.body());
                List<String> labels = new ArrayList<>();
                labels.add(getString(R.string.admin_choose_client));
                int selected = 0;
                for (int i = 0; i < clients.size(); i++) {
                    labels.add(clients.get(i).name + " (" + clients.get(i).email + ")");
                    if (clients.get(i).id == wantedUserId) {
                        selected = i + 1;
                    }
                }
                ArrayAdapter<String> adapter = new ArrayAdapter<>(VehicleFormActivity.this,
                        android.R.layout.simple_spinner_item, labels);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                clientSpinner.setAdapter(adapter);
                clientSpinner.setSelection(selected);
            }

            @Override
            public void onFailure(@NonNull Call<List<UserResponse>> call, @NonNull Throwable t) {
                progress.setVisibility(View.GONE);
                showError(getString(R.string.error_network_short));
            }
        });
    }

    private Integer selectedClientId() {
        int position = clientSpinner.getSelectedItemPosition();
        return position <= 0 || position > clients.size() ? null : clients.get(position - 1).id;
    }

    private void save() {
        errorText.setVisibility(View.GONE);
        String b = text(brand);
        String m = text(model);
        String p = text(plate);
        String i = text(imei);
        String l = text(limit);
        Integer clientId = selectedClientId();
        switch (AdminInput.validateVehicle(b, m, p, i, l, clientId)) {
            case BRAND:
                brand.setError(getString(R.string.vehicle_request_required));
                return;
            case MODEL:
                model.setError(getString(R.string.vehicle_request_required));
                return;
            case PLATE:
                plate.setError(getString(R.string.vehicle_request_required));
                return;
            case IMEI:
                imei.setError(getString(R.string.admin_imei_invalid));
                return;
            case LIMIT:
                limit.setError(getString(R.string.admin_limit_invalid));
                return;
            case CLIENT:
                showError(getString(R.string.admin_choose_client));
                return;
            default:
                break;
        }
        VehicleSaveRequest request = new VehicleSaveRequest(AdminInput.vehicleName(b, m), AdminInput.trim(b),
                m.trim().isEmpty() ? null : m.trim(), AdminInput.plate(p), AdminInput.trim(i), clientId,
                AdminInput.parseLimit(l), listenCheck.isChecked());
        setLoading(true);
        Call<Vehicle> call = vehicleId < 0
                ? ApiClient.admin(this).createVehicle(request)
                : ApiClient.admin(this).updateVehicle(vehicleId, request);
        call.enqueue(new Callback<Vehicle>() {
            @Override
            public void onResponse(@NonNull Call<Vehicle> c, @NonNull Response<Vehicle> response) {
                if (response.isSuccessful()) {
                    if (requestId > 0) {
                        markRequestDone();   // véhicule créé depuis une demande client
                    } else {
                        done();
                    }
                } else {
                    setLoading(false);
                    // 409 : plaque ou IMEI déjà utilisé ; 422 : donnée refusée
                    String detail = ApiErrors.detail(response);
                    showError(detail != null ? detail : getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<Vehicle> c, @NonNull Throwable t) {
                setLoading(false);
                showError(getString(R.string.error_network_short));
            }
        });
    }

    private void markRequestDone() {
        ApiClient.admin(this).markRequestDone(requestId).enqueue(new Callback<VehicleRequestItem>() {
            @Override
            public void onResponse(@NonNull Call<VehicleRequestItem> c, @NonNull Response<VehicleRequestItem> r) {
                done();
            }

            @Override
            public void onFailure(@NonNull Call<VehicleRequestItem> c, @NonNull Throwable t) {
                done(); // le véhicule est créé ; la demande pourra être marquée à la main
            }
        });
    }

    private void done() {
        toast(getString(R.string.admin_saved));
        finish();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        saveButton.setEnabled(!loading);
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }
}
