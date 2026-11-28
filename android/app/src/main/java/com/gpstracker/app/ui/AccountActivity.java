package com.gpstracker.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.gpstracker.app.R;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.demo.DemoMode;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.ChangePasswordRequest;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.util.PasswordInput;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** "Mon compte" : informations (GET /auth/me) et changement du mot de passe. */
public class AccountActivity extends AppCompatActivity {

    private TextView nameText;
    private TextView emailText;
    private TextView roleText;
    private TextInputEditText currentInput;
    private TextInputEditText newInput;
    private TextInputEditText confirmInput;
    private TextView errorText;
    private Button saveButton;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_account);
        DemoBanner.attach(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        nameText = findViewById(R.id.nameText);
        emailText = findViewById(R.id.emailText);
        roleText = findViewById(R.id.roleText);
        currentInput = findViewById(R.id.currentPasswordInput);
        newInput = findViewById(R.id.newPasswordInput);
        confirmInput = findViewById(R.id.confirmPasswordInput);
        errorText = findViewById(R.id.errorText);
        saveButton = findViewById(R.id.saveButton);
        progress = findViewById(R.id.progress);

        saveButton.setOnClickListener(v -> changePassword());
        if (DemoMode.isEnabled(this)) {
            findViewById(R.id.passwordSection).setVisibility(View.GONE); // compte fictif
        }
        findViewById(R.id.workshopButton).setOnClickListener(v -> WorkshopContact.show(this));
        loadUser();
    }

    private void loadUser() {
        ApiClient.auth(this).me().enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(@NonNull Call<UserResponse> call, @NonNull Response<UserResponse> response) {
                UserResponse user = response.body();
                if (response.isSuccessful() && user != null) {
                    nameText.setText(user.name);
                    emailText.setText(user.email);
                    roleText.setText(getString(R.string.role_label, "admin".equals(user.role)
                            ? getString(R.string.role_admin) : getString(R.string.role_client)));
                } else if (response.code() == 401) {
                    backToLogin();
                }
            }

            @Override
            public void onFailure(@NonNull Call<UserResponse> call, @NonNull Throwable t) {
                errorText.setText(R.string.error_network_short);
                errorText.setVisibility(View.VISIBLE);
            }
        });
    }

    private void changePassword() {
        String current = text(currentInput);
        String newPassword = text(newInput);
        String confirm = text(confirmInput);
        errorText.setVisibility(View.GONE);

        int error;
        switch (PasswordInput.validate(current, newPassword, confirm)) {
            case CURRENT_EMPTY: error = R.string.password_error_current; break;
            case TOO_SHORT: error = R.string.password_error_short; break;
            case TOO_LONG: error = R.string.password_error_long; break;
            case MISMATCH: error = R.string.password_error_mismatch; break;
            case SAME_AS_CURRENT: error = R.string.password_error_same; break;
            default: error = 0;
        }
        if (error != 0) {
            showError(getString(error));
            return;
        }

        setLoading(true);
        ApiClient.auth(this).changePassword(new ChangePasswordRequest(current, newPassword))
                .enqueue(new Callback<Void>() {
                    @Override
                    public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                        setLoading(false);
                        if (response.isSuccessful()) {
                            currentInput.setText("");
                            newInput.setText("");
                            confirmInput.setText("");
                            Toast.makeText(AccountActivity.this, R.string.password_changed, Toast.LENGTH_LONG).show();
                        } else if (response.code() == 401) {
                            backToLogin();
                        } else if (response.code() == 400) {
                            String detail = ApiErrors.detail(response);
                            // message du serveur en français : on affiche notre texte traduit
                            showError(detail != null && detail.contains("actuel incorrect")
                                    ? getString(R.string.password_error_wrong_current)
                                    : getString(R.string.password_error_same));
                        } else {
                            showError(getString(R.string.error_server, response.code()));
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                        setLoading(false);
                        showError(getString(R.string.error_network_short));
                    }
                });
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        saveButton.setEnabled(!loading);
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
    }

    private void backToLogin() {
        new TokenManager(this).clear();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }
}
