package com.truptighugase.karyaprovider.ui.auth;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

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
import com.truptighugase.karyaprovider.util.Formats;

import java.util.regex.Pattern;

/**
 * Password reset without leaving the app:
 * <ol>
 * <li>POST /auth/v1/recover sends the "Reset password" email;</li>
 * <li>the user types the code from that email and a new password; the code is checked with POST /auth/v1/verify
 * (type "recovery") and the password set with PUT /auth/v1/user. Then the provider is logged in.</li>
 * </ol>
 * The code needs {{ .Token }} in the Supabase "Reset password" email template.
 */
public class ForgotPasswordActivity extends BaseActivity {

    public static final String EXTRA_EMAIL = "email";
    private static final String STATE_STEP2 = "step2";
    /** Supabase email codes are 6 digits by default and at most 10. */
    private static final Pattern CODE = Pattern.compile("\\d{6,10}");

    private final AuthRepository auth = new AuthRepository();

    private TextInputLayout emailLayout, codeLayout, passwordLayout, confirmLayout;
    private TextInputEditText emailInput, codeInput, passwordInput, confirmInput;
    private MaterialButton sendButton, resetButton, resendButton;
    private View codeStep;
    private TextView subtitle;
    private Cooldown resendCooldown;
    private boolean busy;
    private boolean done;

    public static Intent intent(Context context, @Nullable String email) {
        Intent i = new Intent(context, ForgotPasswordActivity.class);
        if (email != null) i.putExtra(EXTRA_EMAIL, email);
        return i;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forgot_password);
        setupToolbar(getString(R.string.reset_password), true);

        subtitle = findViewById(R.id.subtitle);
        emailLayout = findViewById(R.id.emailLayout);
        codeLayout = findViewById(R.id.codeLayout);
        passwordLayout = findViewById(R.id.passwordLayout);
        confirmLayout = findViewById(R.id.confirmLayout);
        emailInput = findViewById(R.id.emailInput);
        codeInput = findViewById(R.id.codeInput);
        passwordInput = findViewById(R.id.passwordInput);
        confirmInput = findViewById(R.id.confirmInput);
        sendButton = findViewById(R.id.sendButton);
        resetButton = findViewById(R.id.resetButton);
        resendButton = findViewById(R.id.resendButton);
        codeStep = findViewById(R.id.codeStep);
        resendCooldown = new Cooldown(resendButton);

        String email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (savedInstanceState == null && email != null) emailInput.setText(email);

        sendButton.setOnClickListener(v -> send(false));
        resendButton.setOnClickListener(v -> send(true));
        resetButton.setOnClickListener(v -> reset());
        emailInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE && codeStep.getVisibility() != View.VISIBLE) {
                send(false);
                return true;
            }
            return false;
        });
        confirmInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                reset();
                return true;
            }
            return false;
        });
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        // After super, the email field has its text back, which the subtitle shows.
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState.getBoolean(STATE_STEP2)) showCodeStep();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_STEP2, codeStep.getVisibility() == View.VISIBLE);
    }

    private void send(boolean again) {
        if (busy) return;
        emailLayout.setError(null);
        String email = text(emailInput);
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailLayout.setError("Enter a valid email address");
            emailInput.requestFocus();
            return;
        }
        setBusy(true);
        auth.sendPasswordReset(email, new ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isAlive()) return;
                setBusy(false);
                showCodeStep();
                resendCooldown.start(Cooldown.EMAIL_SECONDS);
                codeInput.requestFocus();
                showMessage(again ? "We sent a new code to " + email : "Check your email for the code");
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setBusy(false);
                showMessage(error.getMessage());
            }
        });
    }

    private void showCodeStep() {
        codeStep.setVisibility(View.VISIBLE);
        sendButton.setVisibility(View.GONE);
        // The code belongs to this email: changing it means starting again.
        emailInput.setEnabled(false);
        emailLayout.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        emailLayout.setEndIconDrawable(R.drawable.ic_edit);
        emailLayout.setEndIconContentDescription(getString(R.string.change_email));
        emailLayout.setEndIconOnClickListener(v -> changeEmail());
        subtitle.setText(getString(R.string.forgot_code_sent, text(emailInput)));
    }

    private void changeEmail() {
        if (busy) return;
        resendCooldown.reset();
        codeStep.setVisibility(View.GONE);
        sendButton.setVisibility(View.VISIBLE);
        emailInput.setEnabled(true);
        emailLayout.setEndIconMode(TextInputLayout.END_ICON_NONE);
        subtitle.setText(R.string.forgot_subtitle);
        emailInput.requestFocus();
    }

    private void reset() {
        if (busy) return;
        for (TextInputLayout l : new TextInputLayout[]{codeLayout, passwordLayout, confirmLayout}) l.setError(null);
        String email = text(emailInput);
        String code = text(codeInput);
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();
        String confirm = confirmInput.getText() == null ? "" : confirmInput.getText().toString();

        // Checked before sending, because the code can be used only once.
        if (!auth.hasRecoverySessionFor(email) && !CODE.matcher(code).matches()) {
            codeLayout.setError("Enter the code from the email");
            codeInput.requestFocus();
            return;
        }
        if (password.length() < Formats.MIN_PASSWORD) {
            passwordLayout.setError("Use at least 8 characters");
            passwordInput.requestFocus();
            return;
        }
        if (!confirm.equals(password)) {
            confirmLayout.setError("Passwords do not match");
            confirmInput.requestFocus();
            return;
        }

        setBusy(true);
        auth.resetPassword(email, code, password, new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile profile) {
                if (!isAlive()) return;
                done = true;
                startActivity(new Intent(ForgotPasswordActivity.this, DashboardActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                finish();
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setBusy(false);
                if (error.getKind() == ApiError.Kind.WRONG_ROLE) {
                    // The password was changed, but this isn't a provider account.
                    done = true;
                    goToLogin("Your password was changed. " + error.getMessage());
                    return;
                }
                String c = error.getCode();
                if (c.equals("otp_expired")) {
                    codeLayout.setError(error.getMessage());
                    codeInput.requestFocus();
                } else if (c.equals("same_password") || c.equals("weak_password")) {
                    passwordLayout.setError(error.getMessage());
                    passwordInput.requestFocus();
                } else {
                    showMessage(error.getMessage());
                }
            }
        });
    }

    private void setBusy(boolean value) {
        busy = value;
        setLoading(value);
        sendButton.setEnabled(!value);
        resetButton.setEnabled(!value);
        if (!resendCooldown.isRunning()) resendButton.setEnabled(!value);
    }

    @Override
    protected void onDestroy() {
        resendCooldown.cancel();
        // The code was accepted (which logs in) but no new password was set: don't leave that login behind.
        if (isFinishing() && !done && auth.hasRecoverySessionFor(text(emailInput))) {
            auth.signOut(new ApiCallback<Void>() {
                @Override
                public void onSuccess(Void result) {
                }

                @Override
                public void onError(ApiError error) {
                }
            });
        }
        super.onDestroy();
    }
}
