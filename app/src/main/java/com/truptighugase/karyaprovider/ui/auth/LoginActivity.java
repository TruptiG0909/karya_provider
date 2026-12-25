package com.truptighugase.karyaprovider.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.AuthRepository;
import com.truptighugase.karyaprovider.model.Profile;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.common.Cooldown;
import com.truptighugase.karyaprovider.ui.dashboard.DashboardActivity;

/** Provider login with Supabase Auth (email + password). Customer accounts are refused. */
public class LoginActivity extends BaseActivity {

    public static final String EXTRA_MESSAGE = "message";
    public static final String EXTRA_EMAIL = "email";

    private final AuthRepository auth = new AuthRepository();
    private TextInputLayout emailLayout, passwordLayout;
    private TextInputEditText emailInput, passwordInput;
    private MaterialButton loginButton, resendButton;
    private Cooldown resendCooldown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        emailLayout = findViewById(R.id.emailLayout);
        passwordLayout = findViewById(R.id.passwordLayout);
        emailInput = findViewById(R.id.emailInput);
        passwordInput = findViewById(R.id.passwordInput);
        loginButton = findViewById(R.id.loginButton);
        resendButton = findViewById(R.id.resendButton);
        resendCooldown = new Cooldown(resendButton);
        resendButton.setOnClickListener(v -> resendConfirmation());
        findViewById(R.id.forgotLink).setOnClickListener(v -> {
            String typed = text(emailInput);
            startActivity(ForgotPasswordActivity.intent(this,
                    Patterns.EMAIL_ADDRESS.matcher(typed).matches() ? typed : null));
        });

        String email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (email != null) emailInput.setText(email);

        loginButton.setOnClickListener(v -> attemptLogin());
        passwordInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });
        findViewById(R.id.registerLink).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));

        String message = getIntent().getStringExtra(EXTRA_MESSAGE);
        if (message != null && savedInstanceState == null) showMessage(message);
    }

    private void attemptLogin() {
        emailLayout.setError(null);
        passwordLayout.setError(null);
        String email = text(emailInput);
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailLayout.setError("Enter a valid email address");
            emailInput.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            passwordLayout.setError("Enter your password");
            passwordInput.requestFocus();
            return;
        }

        setBusy(true);
        auth.signIn(email, password, new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile profile) {
                if (!isAlive()) return;
                Intent intent = new Intent(LoginActivity.this, DashboardActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setBusy(false);
                // Unconfirmed email: offer to send the confirmation link again.
                resendButton.setVisibility("email_not_confirmed".equals(error.getCode()) ? View.VISIBLE : View.GONE);
                // Stay on this screen even for a customer account: show why it was refused.
                showMessage(error.getMessage());
            }
        });
    }

    private void resendConfirmation() {
        String email = text(emailInput);
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailLayout.setError("Enter a valid email address");
            emailInput.requestFocus();
            return;
        }
        resendButton.setEnabled(false);
        auth.resendConfirmation(email, new ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isAlive()) return;
                resendCooldown.start(Cooldown.EMAIL_SECONDS);
                showMessage("We sent a new confirmation link to " + email + ". Open it, then log in.");
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                resendButton.setEnabled(true);
                showMessage(error.getMessage());
            }
        });
    }

    @Override
    protected void onDestroy() {
        resendCooldown.cancel();
        super.onDestroy();
    }

    private void setBusy(boolean busy) {
        findViewById(R.id.progress).setVisibility(busy ? View.VISIBLE : View.GONE);
        loginButton.setEnabled(!busy);
        emailInput.setEnabled(!busy);
        passwordInput.setEnabled(!busy);
    }
}
