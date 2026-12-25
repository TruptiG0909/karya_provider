package com.truptighugase.karyaprovider.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.AuthRepository;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.common.Cooldown;
import com.truptighugase.karyaprovider.ui.dashboard.DashboardActivity;
import com.truptighugase.karyaprovider.util.Formats;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Provider registration. The account is created with role = "provider" in the signup metadata; the existing
 * karya_new_user trigger creates the matching public.profiles row (with name, username, mobileno, gender, email).
 */
public class RegisterActivity extends BaseActivity {

    private final AuthRepository auth = new AuthRepository();
    private TextInputLayout nameLayout, usernameLayout, emailLayout, mobileLayout, passwordLayout, confirmLayout;
    private TextInputEditText nameInput, usernameInput, emailInput, mobileInput, passwordInput, confirmInput;
    private MaterialButtonToggleGroup genderGroup;
    private MaterialButton registerButton;
    @Nullable
    private Cooldown resendCooldown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        nameLayout = findViewById(R.id.nameLayout);
        usernameLayout = findViewById(R.id.usernameLayout);
        emailLayout = findViewById(R.id.emailLayout);
        mobileLayout = findViewById(R.id.mobileLayout);
        passwordLayout = findViewById(R.id.passwordLayout);
        confirmLayout = findViewById(R.id.confirmLayout);
        nameInput = findViewById(R.id.nameInput);
        usernameInput = findViewById(R.id.usernameInput);
        emailInput = findViewById(R.id.emailInput);
        mobileInput = findViewById(R.id.mobileInput);
        passwordInput = findViewById(R.id.passwordInput);
        confirmInput = findViewById(R.id.confirmInput);
        genderGroup = findViewById(R.id.genderGroup);
        registerButton = findViewById(R.id.registerButton);

        registerButton.setOnClickListener(v -> attemptRegister());
        findViewById(R.id.loginLink).setOnClickListener(v -> finish());
    }

    private String selectedGender() {
        int id = genderGroup.getCheckedButtonId();
        if (id == R.id.genderMale) return "Male";
        if (id == R.id.genderFemale) return "Female";
        if (id == R.id.genderOther) return "Other";
        return "";
    }

    private boolean validate() {
        for (TextInputLayout l : new TextInputLayout[]{nameLayout, usernameLayout, emailLayout, mobileLayout, passwordLayout, confirmLayout}) {
            l.setError(null);
        }
        if (text(nameInput).isEmpty()) return fail(nameLayout, nameInput, "Enter your full name");
        String username = text(usernameInput);
        if (username.length() < 3) return fail(usernameLayout, usernameInput, "Choose a username of at least 3 characters");
        if (username.contains(" ")) return fail(usernameLayout, usernameInput, "A username can't contain spaces");
        if (!Patterns.EMAIL_ADDRESS.matcher(text(emailInput)).matches()) return fail(emailLayout, emailInput, "Enter a valid email address");
        if (!Formats.MOBILE.matcher(text(mobileInput)).matches()) return fail(mobileLayout, mobileInput, "Enter a valid 10-digit mobile number");
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();
        if (password.length() < Formats.MIN_PASSWORD) return fail(passwordLayout, passwordInput, "Use at least 8 characters");
        String confirm = confirmInput.getText() == null ? "" : confirmInput.getText().toString();
        if (!confirm.equals(password)) return fail(confirmLayout, confirmInput, "Passwords do not match");
        return true;
    }

    private static boolean fail(TextInputLayout layout, TextInputEditText input, String message) {
        layout.setError(message);
        input.requestFocus();
        return false;
    }

    private void attemptRegister() {
        if (!validate()) return;
        String email = text(emailInput);
        setBusy(true);
        auth.signUp(email, passwordInput.getText().toString(), text(usernameInput), text(nameInput),
                text(mobileInput), selectedGender(), new ApiCallback<AuthRepository.SignUpResult>() {
                    @Override
                    public void onSuccess(AuthRepository.SignUpResult result) {
                        if (!isAlive()) return;
                        if (result == AuthRepository.SignUpResult.SIGNED_IN) {
                            startActivity(new Intent(RegisterActivity.this, DashboardActivity.class)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                            finish();
                        } else {
                            setBusy(false);
                            showConfirmEmailDialog(email);
                        }
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (!isAlive()) return;
                        setBusy(false);
                        showServerError(error);
                    }
                });
    }

    /** After sign-up with email confirmation on: explains the next step and lets the user resend the link. */
    private void showConfirmEmailDialog(String email) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Confirm your email")
                .setMessage("We sent a confirmation link to " + email
                        + ". Open it, then log in with your email and password.\n\nCan't find it? Check your spam folder.")
                .setCancelable(false)
                .setNeutralButton(R.string.resend_email, null)
                .setPositiveButton("Go to login", (d, w) -> {
                    startActivity(new Intent(RegisterActivity.this, LoginActivity.class)
                            .putExtra(LoginActivity.EXTRA_EMAIL, email)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    finish();
                })
                .create();
        dialog.setOnShowListener(d -> {
            Button resend = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            resendCooldown = new Cooldown(resend);
            // The first email was just sent.
            resendCooldown.start(Cooldown.EMAIL_SECONDS);
            // Set here, not in the builder, so tapping it doesn't close the dialog.
            resend.setOnClickListener(v -> {
                resend.setEnabled(false);
                auth.resendConfirmation(email, new ApiCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (!isAlive()) return;
                        resendCooldown.start(Cooldown.EMAIL_SECONDS);
                        Toast.makeText(RegisterActivity.this, "Sent again to " + email, Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (!isAlive()) return;
                        resend.setEnabled(true);
                        Toast.makeText(RegisterActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            });
        });
        dialog.show();
    }

    @Override
    protected void onDestroy() {
        if (resendCooldown != null) resendCooldown.cancel();
        super.onDestroy();
    }

    /** Supabase Auth error codes that are about the email address itself. */
    private static final Set<String> EMAIL_ERROR_CODES = new HashSet<>(Arrays.asList(
            "email_address_invalid", "email_address_not_authorized", "email_exists", "user_already_exists"));

    /**
     * Shows a sign-up error under the field it is about (email, username or password), and only falls
     * back to a pop-up message for errors that belong to no field (network, server, rate limit...).
     */
    private void showServerError(ApiError error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        String lower = message.toLowerCase(Locale.ROOT);
        String code = error.getCode();

        TextInputLayout layout = null;
        TextInputEditText input = null;
        if (lower.contains("username")) {
            layout = usernameLayout;
            input = usernameInput;
        } else if (EMAIL_ERROR_CODES.contains(code) || lower.contains("email")) {
            layout = emailLayout;
            input = emailInput;
        } else if (code.equals("weak_password") || lower.contains("password")) {
            layout = passwordLayout;
            input = passwordInput;
        }

        if (layout == null || error.getKind() == ApiError.Kind.NETWORK || error.getKind() == ApiError.Kind.SERVER) {
            showMessage(message);
            return;
        }
        layout.setError(message);
        input.requestFocus();
        // Leave the error until the user changes that field.
        final TextInputLayout target = layout;
        final TextInputEditText field = input;
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override
            public void afterTextChanged(Editable s) {
                target.setError(null);
                field.removeTextChangedListener(this);
            }
        });
    }

    private void setBusy(boolean busy) {
        findViewById(R.id.progress).setVisibility(busy ? View.VISIBLE : View.GONE);
        registerButton.setEnabled(!busy);
    }
}
