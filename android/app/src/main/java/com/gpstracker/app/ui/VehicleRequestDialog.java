package com.gpstracker.app.ui;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.VehicleRequestCreate;
import com.gpstracker.app.api.model.VehicleRequestItem;
import com.gpstracker.app.demo.DemoMode;
import com.gpstracker.app.util.VehicleRequestInput;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * "Ajouter un véhicule" : le client ne crée pas le véhicule lui-même.
 * Il envoie une DEMANDE : au serveur (POST /vehicle-requests) et à l'atelier sur WhatsApp.
 */
public final class VehicleRequestDialog {

    private VehicleRequestDialog() {
    }

    public static void show(Activity activity, String userName, String userEmail) {
        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(padding, padding / 2, padding, 0);

        EditText brandInput = field(activity, form, R.string.vehicle_request_brand, InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText modelInput = field(activity, form, R.string.vehicle_request_model, InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText plateInput = field(activity, form, R.string.vehicle_request_plate, InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        plateInput.setTextDirection(View.TEXT_DIRECTION_LTR);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.vehicle_request_title)
                .setMessage(R.string.vehicle_request_explain)
                .setView(form)
                .setPositiveButton(R.string.vehicle_request_send, null) // validé ci-dessous
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String brand = brandInput.getText().toString();
            String model = modelInput.getText().toString();
            String plate = plateInput.getText().toString();
            switch (VehicleRequestInput.validate(brand, model, plate)) {
                case BRAND:
                    brandInput.setError(activity.getString(R.string.vehicle_request_required));
                    return;
                case MODEL:
                    modelInput.setError(activity.getString(R.string.vehicle_request_required));
                    return;
                case PLATE:
                    plateInput.setError(activity.getString(R.string.vehicle_request_required));
                    return;
                default:
                    break;
            }
            dialog.dismiss();
            send(activity, new VehicleRequestCreate(VehicleRequestInput.clean(brand),
                    VehicleRequestInput.clean(model), VehicleRequestInput.normalizePlate(plate)), userName, userEmail);
        }));
        dialog.show();
    }

    private static EditText field(Activity activity, LinearLayout form, int hint, int capFlag) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | capFlag);
        form.addView(input);
        return input;
    }

    /** 1. Serveur, puis 2. WhatsApp de l'atelier. */
    private static void send(Activity activity, VehicleRequestCreate request, String userName, String userEmail) {
        ApiClient.vehicles(activity).createVehicleRequest(request).enqueue(new Callback<VehicleRequestItem>() {
            @Override
            public void onResponse(@NonNull Call<VehicleRequestItem> call,
                                   @NonNull Response<VehicleRequestItem> response) {
                VehicleRequestItem saved = response.body();
                if (response.isSuccessful() && saved != null) {
                    String message = activity.getString(R.string.vehicle_request_message, request.brand,
                            request.model, request.plate, safe(userName), safe(userEmail), saved.id);
                    if (DemoMode.isEnabled(activity)) {
                        showDemoMessage(activity, message);
                    } else {
                        Toast.makeText(activity, R.string.vehicle_request_saved, Toast.LENGTH_LONG).show();
                        WorkshopContact.openWhatsApp(activity, message);
                    }
                } else {
                    // 409 : trop de demandes en attente ; 422 : formulaire refusé
                    String detail = ApiErrors.detail(response);
                    Toast.makeText(activity, detail != null ? detail
                            : activity.getString(R.string.error_server, response.code()), Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<VehicleRequestItem> call, @NonNull Throwable t) {
                // Serveur injoignable : on peut quand même prévenir l'atelier sur WhatsApp
                String message = activity.getString(R.string.vehicle_request_message_offline, request.brand,
                        request.model, request.plate, safe(userName), safe(userEmail));
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.vehicle_request_offline_title)
                        .setMessage(R.string.vehicle_request_offline)
                        .setPositiveButton(R.string.workshop_whatsapp, (d, w) -> WorkshopContact.openWhatsApp(activity, message))
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            }
        });
    }

    /**
     * Mode démo : la demande est enregistrée dans la démo, mais on n'envoie PAS
     * automatiquement de faux message au vrai atelier. On montre le message.
     */
    private static void showDemoMessage(Activity activity, String message) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.vehicle_request_demo_title)
                .setMessage(activity.getString(R.string.vehicle_request_demo) + "\n\n" + message)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.vehicle_request_demo_open, (d, w) -> WorkshopContact.openWhatsApp(activity, message))
                .show();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
