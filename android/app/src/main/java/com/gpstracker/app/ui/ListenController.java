package com.gpstracker.app.ui;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.ListenInfo;
import com.gpstracker.app.api.model.ListenRequest;
import com.gpstracker.app.util.PositionFormatter;

import java.time.ZoneId;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Bouton "Écouter le véhicule" : le boîtier appelle le téléphone du propriétaire.
 * - affiché seulement si le boîtier le supporte ET que l'utilisateur est le propriétaire
 * - 1re utilisation : texte légal + case à cocher obligatoire
 * - chaque utilisation est journalisée par le serveur (bouton "Journal")
 */
public class ListenController {

    private final AppCompatActivity activity;
    private final int vehicleId;
    private final Button button;
    private ListenInfo info;
    private boolean busy;

    public ListenController(AppCompatActivity activity, int vehicleId, Button button) {
        this.activity = activity;
        this.vehicleId = vehicleId;
        this.button = button;
        button.setVisibility(View.GONE); // masqué tant qu'on ne sait pas si c'est autorisé
        button.setOnClickListener(v -> showDialog());
    }

    public void load() {
        ApiClient.vehicles(activity).listenInfo(vehicleId).enqueue(new Callback<ListenInfo>() {
            @Override
            public void onResponse(@NonNull Call<ListenInfo> call, @NonNull Response<ListenInfo> response) {
                info = response.isSuccessful() ? response.body() : null;
                button.setVisibility(info != null && info.allowed ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<ListenInfo> call, @NonNull Throwable t) {
                button.setVisibility(View.GONE);
            }
        });
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private void showDialog() {
        if (info == null || busy) {
            return;
        }
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);

        CheckBox consent = null;
        if (!info.consentGiven) {
            TextView legal = new TextView(activity);
            legal.setText(info.consentText);
            legal.setTextColor(ContextCompat.getColor(activity, R.color.text_secondary));
            ScrollView scroll = new ScrollView(activity);
            scroll.addView(legal);
            box.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170)));
            consent = new CheckBox(activity);
            consent.setText(R.string.listen_consent_check);
            box.addView(consent);
        } else {
            TextView message = new TextView(activity);
            message.setText(info.phone != null
                    ? activity.getString(R.string.listen_confirm_message, info.phone)
                    : activity.getString(R.string.listen_confirm_no_phone));
            box.addView(message);
        }

        TextInputEditText phoneInput = null;
        if (info.phone == null) {
            TextInputLayout layout = new TextInputLayout(activity);
            layout.setHint(activity.getString(R.string.listen_phone_hint));
            phoneInput = new TextInputEditText(layout.getContext());
            phoneInput.setInputType(InputType.TYPE_CLASS_PHONE);
            layout.addView(phoneInput);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            box.addView(layout, lp);
        }

        final CheckBox consentBox = consent;
        final TextInputEditText phoneBox = phoneInput;
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(info.consentGiven ? R.string.listen_confirm_title : R.string.listen_consent_title)
                .setView(box)
                .setPositiveButton(R.string.listen_send, (d, w) -> send(consentBox != null && consentBox.isChecked(),
                        phoneBox == null ? null : text(phoneBox)))
                .setNeutralButton(R.string.listen_history, (d, w) -> showHistory())
                .setNegativeButton(R.string.action_cancel, null)
                .show();

        // "Lancer l'appel" actif seulement si la case est cochée et le numéro rempli
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Runnable refresh = () -> positive.setEnabled((consentBox == null || consentBox.isChecked())
                && (phoneBox == null || !text(phoneBox).isEmpty()));
        refresh.run();
        if (consentBox != null) {
            consentBox.setOnCheckedChangeListener((b, checked) -> refresh.run());
        }
        if (phoneBox != null) {
            phoneBox.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    refresh.run();
                }
            });
        }
    }

    private void send(boolean consent, String phone) {
        busy = true;
        button.setEnabled(false);
        ApiClient.vehicles(activity).listen(vehicleId, new ListenRequest(consent, phone))
                .enqueue(new Callback<ListenInfo.ListenCommand>() {
                    @Override
                    public void onResponse(@NonNull Call<ListenInfo.ListenCommand> call,
                                           @NonNull Response<ListenInfo.ListenCommand> response) {
                        done();
                        ListenInfo.ListenCommand cmd = response.body();
                        if (response.isSuccessful() && cmd != null) {
                            message("simulated".equals(cmd.status)
                                    ? activity.getString(R.string.listen_simulated, cmd.phone)
                                    : activity.getString(R.string.listen_sent, cmd.phone));
                        } else {
                            String detail = ApiErrors.detail(response);
                            message(detail != null ? detail
                                    : activity.getString(R.string.error_server, response.code()));
                        }
                        load(); // consentement, numéro et journal à jour
                    }

                    @Override
                    public void onFailure(@NonNull Call<ListenInfo.ListenCommand> call, @NonNull Throwable t) {
                        done();
                        message(activity.getString(R.string.error_network_short));
                    }
                });
    }

    private void done() {
        busy = false;
        button.setEnabled(true);
    }

    private void showHistory() {
        StringBuilder sb = new StringBuilder();
        if (info.commands == null || info.commands.isEmpty()) {
            sb.append(activity.getString(R.string.listen_history_empty));
        } else {
            for (ListenInfo.ListenCommand c : info.commands) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(activity.getString(R.string.listen_log_line,
                        PositionFormatter.dateTime(c.createdAt, ZoneId.systemDefault()), c.phone, status(c.status)));
            }
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.listen_history_title)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private String status(String value) {
        if ("sent".equals(value)) {
            return activity.getString(R.string.listen_status_sent);
        }
        if ("simulated".equals(value)) {
            return activity.getString(R.string.listen_status_simulated);
        }
        return activity.getString(R.string.listen_status_failed);
    }

    private void message(String text) {
        new MaterialAlertDialogBuilder(activity)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
