package com.gpstracker.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.LoginRequest;
import com.gpstracker.app.api.model.TokenResponse;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ServerConfig;
import com.gpstracker.app.demo.DemoMode;
import com.gpstracker.app.util.LoginValidator;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Écran de connexion : appelle POST /auth/login et garde le token. */
public class LoginActivity extends AppCompatActivity {

    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText emailInput;
    private TextInputEditText passwordInput;
    private Button loginButton;
    private ProgressBar progress;
    private TextView errorText;

    private TokenManager tokenManager;
    private Call<TokenResponse> pendingCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tokenManager = new TokenManager(this);

        // Déjà connecté (token valide) : on passe directement à l'écran principal
        if (tokenManager.isLoggedIn()) {
            openMain();
            return;
        }

        setContentView(R.layout.activity_login);
        UpdateChecker.check(this);
        emailLayout = findViewById(R.id.emailLayout);
        passwordLayout = findViewById(R.id.passwordLayout);
        emailInput = findViewById(R.id.emailInput);
        passwordInput = findViewById(R.id.passwordInput);
        loginButton = findViewById(R.id.loginButton);
        progress = findViewById(R.id.progress);
        errorText = findViewById(R.id.errorText);

        loginButton.setOnClickListener(v -> attemptLogin());
        findViewById(R.id.languageButton).setOnClickListener(v -> LanguageHelper.showPicker(this));
        findViewById(R.id.demoButton).setOnClickListener(v -> startDemo());
        // Réglage caché : appui long sur le titre
        findViewById(R.id.appTitle).setOnLongClickListener(v -> {
            ServerDialog.show(this);
            return true;
        });
        // Touche "OK" du clavier dans le champ mot de passe = se connecter
        passwordInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });
    }

    private void attemptLogin() {
        String email = text(emailInput);
        String password = text(passwordInput);

        emailLayout.setError(null);
        passwordLayout.setError(null);
        errorText.setVisibility(View.GONE);

        switch (LoginValidator.validate(email, password)) {
            case EMAIL_EMPTY:
                emailLayout.setError(getString(R.string.error_email_empty));
                return;
            case EMAIL_INVALID:
                emailLayout.setError(getString(R.string.error_email_invalid));
                return;
            case PASSWORD_EMPTY:
                passwordLayout.setError(getString(R.string.error_password_empty));
                return;
            default:
                break;
        }

        setLoading(true);
        pendingCall = ApiClient.auth(this)
                .login(new LoginRequest(LoginValidator.normalizeEmail(email), password));
        pendingCall.enqueue(new Callback<TokenResponse>() {
            @Override
            public void onResponse(@NonNull Call<TokenResponse> call,
                                   @NonNull Response<TokenResponse> response) {
                setLoading(false);
                TokenResponse body = response.body();
                if (response.isSuccessful() && body != null && body.accessToken != null) {
                    tokenManager.saveToken(body.accessToken, body.expiresIn);
                    openMain();
                } else if (response.code() == 401) {
                    showError(getString(R.string.error_bad_credentials));
                } else if (response.code() == 422) {
                    showError(getString(R.string.error_email_invalid));
                } else {
                    showError(getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<TokenResponse> call, @NonNull Throwable t) {
                if (call.isCanceled()) {
                    return;
                }
                setLoading(false);
                showError(getString(R.string.error_network, ServerConfig.getBaseUrl(LoginActivity.this)));
            }
        });
    }

    /** Mode démo sans serveur : choix "Client démo" ou "Admin démo". */
    private void startDemo() {
        String[] choices = {getString(R.string.demo_as_client), getString(R.string.demo_as_admin)};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.demo_choose_title)
                .setItems(choices, (d, which) -> {
                    DemoMode.setEnabled(this, true, which == 1);
                    ApiClient.reset();
                    tokenManager.saveToken("demo-token", 30L * 24 * 3600);
                    openMain();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        loginButton.setEnabled(!loading);
        emailInput.setEnabled(!loading);
        passwordInput.setEnabled(!loading);
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    @Override
    protected void onDestroy() {
        if (pendingCall != null) {
            pendingCall.cancel();
        }
        super.onDestroy();
    }
}
