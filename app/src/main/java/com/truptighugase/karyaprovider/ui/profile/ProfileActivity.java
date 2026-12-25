package com.truptighugase.karyaprovider.ui.profile;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.AuthRepository;
import com.truptighugase.karyaprovider.data.repository.ProfileRepository;
import com.truptighugase.karyaprovider.model.Profile;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.common.DetailRows;
import com.truptighugase.karyaprovider.util.Formats;

/**
 * The provider's row in public.profiles. The UPI ID is what customers see on the payment screen of the consumer
 * app (payment_upi()), so providers should fill it in.
 */
public class ProfileActivity extends BaseActivity {

    private final ProfileRepository profiles = new ProfileRepository();
    private final AuthRepository auth = new AuthRepository();

    private ViewGroup accountRows;
    private TextInputLayout nameLayout, mobileLayout, upiLayout;
    private TextInputEditText nameInput, mobileInput, upiInput;
    private MaterialButtonToggleGroup genderGroup;
    private MaterialButton saveButton, deleteButton;
    private boolean deleting;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        setupToolbar(getString(R.string.profile), true);

        accountRows = findViewById(R.id.accountRows);
        nameLayout = findViewById(R.id.nameLayout);
        mobileLayout = findViewById(R.id.mobileLayout);
        upiLayout = findViewById(R.id.upiLayout);
        nameInput = findViewById(R.id.nameInput);
        mobileInput = findViewById(R.id.mobileInput);
        upiInput = findViewById(R.id.upiInput);
        genderGroup = findViewById(R.id.genderGroup);
        saveButton = findViewById(R.id.saveButton);

        deleteButton = findViewById(R.id.deleteAccountButton);
        saveButton.setOnClickListener(v -> save());
        deleteButton.setOnClickListener(v -> confirmDeleteAccount());
        findViewById(R.id.logoutButton).setOnClickListener(v ->
                confirm("Log out", "Log out of Karya Provider on this phone?", "Log out", this::logout));
        load();
    }

    private void load() {
        setLoading(true);
        profiles.getMyProfile(new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile p) {
                if (!isAlive()) return;
                setLoading(false);
                fill(p);
                saveButton.setEnabled(true);
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                showError(error, ProfileActivity.this::load);
            }
        });
    }

    private void fill(Profile p) {
        accountRows.removeAllViews();
        DetailRows.add(accountRows, "Username", p.username);
        DetailRows.add(accountRows, "Email", p.emailid);
        DetailRows.add(accountRows, "Account", p.isProvider() ? "Service provider" : "Customer");
        nameInput.setText(p.name);
        mobileInput.setText(p.mobileno);
        upiInput.setText(p.upiId);
        if ("Male".equals(p.gender)) genderGroup.check(R.id.genderMale);
        else if ("Female".equals(p.gender)) genderGroup.check(R.id.genderFemale);
        else if ("Other".equals(p.gender)) genderGroup.check(R.id.genderOther);
        else genderGroup.clearChecked();
    }

    private String selectedGender() {
        int id = genderGroup.getCheckedButtonId();
        if (id == R.id.genderMale) return "Male";
        if (id == R.id.genderFemale) return "Female";
        if (id == R.id.genderOther) return "Other";
        return "";
    }

    private void save() {
        nameLayout.setError(null);
        mobileLayout.setError(null);
        upiLayout.setError(null);
        if (text(nameInput).isEmpty()) {
            nameLayout.setError("Enter your name");
            return;
        }
        if (!Formats.MOBILE.matcher(text(mobileInput)).matches()) {
            mobileLayout.setError("Enter a valid 10-digit mobile number");
            return;
        }
        String upi = text(upiInput);
        if (!upi.isEmpty() && !Formats.UPI.matcher(upi).matches()) {
            upiLayout.setError("Enter a valid UPI ID, like name@bank");
            return;
        }
        setLoading(true);
        saveButton.setEnabled(false);
        profiles.updateMyProfile(text(nameInput), text(mobileInput), selectedGender(), upi, new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile p) {
                if (!isAlive()) return;
                setLoading(false);
                saveButton.setEnabled(true);
                fill(p);
                showMessage("Profile saved");
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setLoading(false);
                saveButton.setEnabled(true);
                showError(error);
            }
        });
    }

    /** Asks twice in one dialog: explains what is deleted, and enables the button only after typing DELETE. */
    private void confirmDeleteAccount() {
        if (deleting) return;
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(R.string.delete_account_hint);
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSingleLine(true);
        layout.addView(input);
        FrameLayout container = new FrameLayout(this);
        container.setPadding(pad, pad / 3, pad, 0);
        container.addView(layout);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_account_title)
                .setMessage(R.string.delete_account_message)
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_forever, (d, w) -> deleteAccount())
                .create();
        dialog.setOnShowListener(d -> {
            Button delete = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            delete.setTextColor(ContextCompat.getColor(this, R.color.red));
            delete.setEnabled(false);
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override
                public void afterTextChanged(Editable s) {
                    delete.setEnabled(s.toString().trim().equalsIgnoreCase(getString(R.string.delete_account_confirm_word)));
                }
            });
        });
        dialog.show();
    }

    private void deleteAccount() {
        setDeleting(true);
        auth.deleteAccount(new ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isAlive()) return;
                goToLogin(getString(R.string.account_deleted));
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setDeleting(false);
                if (error.isSessionExpired()) {
                    showError(error);
                    return;
                }
                // Explained in a dialog, since the user has to do something (e.g. close open bookings) first.
                new MaterialAlertDialogBuilder(ProfileActivity.this)
                        .setTitle("Account not deleted")
                        .setMessage(error.getMessage())
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }

    private void setDeleting(boolean value) {
        deleting = value;
        setLoading(value);
        deleteButton.setEnabled(!value);
        saveButton.setEnabled(!value);
        findViewById(R.id.logoutButton).setEnabled(!value);
    }

    private void logout() {
        setLoading(true);
        auth.signOut(new ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                goToLogin(null);
            }

            @Override
            public void onError(ApiError error) {
                goToLogin(null);
            }
        });
    }
}
