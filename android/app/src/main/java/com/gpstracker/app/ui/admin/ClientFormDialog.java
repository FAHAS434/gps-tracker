package com.gpstracker.app.ui.admin;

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
import com.gpstracker.app.api.model.ClientSaveRequest;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.util.AdminInput;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Créer (client == null) ou modifier un client : nom, téléphone, email, mot de passe. */
public final class ClientFormDialog {

    private ClientFormDialog() {
    }

    public static void show(Activity activity, UserResponse client, Runnable onSaved) {
        boolean creating = client == null;
        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(padding, padding / 2, padding, 0);

        EditText name = field(activity, form, R.string.admin_client_name,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText phone = field(activity, form, R.string.admin_client_phone, InputType.TYPE_CLASS_PHONE);
        EditText email = field(activity, form, R.string.email_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field(activity, form, creating ? R.string.admin_client_password
                : R.string.admin_client_password_optional,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        phone.setTextDirection(View.TEXT_DIRECTION_LTR);
        email.setTextDirection(View.TEXT_DIRECTION_LTR);
        password.setTextDirection(View.TEXT_DIRECTION_LTR);
        if (!creating) {
            name.setText(client.name);
            phone.setText(client.phone);
            email.setText(client.email);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(creating ? R.string.admin_client_new : R.string.admin_client_edit)
                .setView(form)
                .setPositiveButton(R.string.password_save, null) // validé ci-dessous
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pw = password.getText().toString();
            switch (AdminInput.validateClient(name.getText().toString(), email.getText().toString(),
                    phone.getText().toString(), pw, creating)) {
                case NAME:
                    name.setError(activity.getString(R.string.vehicle_request_required));
                    return;
                case EMAIL:
                    email.setError(activity.getString(R.string.error_email_invalid));
                    return;
                case PHONE:
                    phone.setError(activity.getString(R.string.admin_client_phone_invalid));
                    return;
                case PASSWORD:
                    password.setError(activity.getString(R.string.password_error_short));
                    return;
                default:
                    break;
            }
            String phoneValue = AdminInput.trim(phone.getText().toString());
            ClientSaveRequest request = new ClientSaveRequest(AdminInput.trim(name.getText().toString()),
                    AdminInput.trim(email.getText().toString()), phoneValue.isEmpty() ? null : phoneValue,
                    pw.isEmpty() ? null : pw, creating);
            Call<UserResponse> call = creating
                    ? ApiClient.admin(activity).createClient(request)
                    : ApiClient.admin(activity).updateClient(client.id, request);
            call.enqueue(new Callback<UserResponse>() {
                @Override
                public void onResponse(@NonNull Call<UserResponse> c, @NonNull Response<UserResponse> response) {
                    if (response.isSuccessful()) {
                        dialog.dismiss();
                        Toast.makeText(activity, R.string.admin_saved, Toast.LENGTH_SHORT).show();
                        onSaved.run();
                    } else {
                        // 409 : email déjà utilisé ; 422 : donnée refusée
                        String detail = ApiErrors.detail(response);
                        Toast.makeText(activity, detail != null ? detail
                                : activity.getString(R.string.error_server, response.code()), Toast.LENGTH_LONG).show();
                    }
                }

                @Override
                public void onFailure(@NonNull Call<UserResponse> c, @NonNull Throwable t) {
                    Toast.makeText(activity, R.string.error_network_short, Toast.LENGTH_LONG).show();
                }
            });
        }));
        dialog.show();
    }

    private static EditText field(Activity activity, LinearLayout form, int hint, int inputType) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setInputType(inputType);
        form.addView(input);
        return input;
    }
}
