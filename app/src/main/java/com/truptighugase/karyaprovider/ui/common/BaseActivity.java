package com.truptighugase.karyaprovider.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.annotation.LayoutRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.ui.auth.LoginActivity;

/** Shared behaviour of every screen: edge-to-edge insets, toolbar, loading bar, errors and confirmations. */
public abstract class BaseActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
    }

    @Override
    public void setContentView(@LayoutRes int layoutResID) {
        super.setContentView(layoutResID);
        applyInsets();
    }

    /** Keeps content clear of the status bar, navigation bar, cutouts and keyboard. */
    private void applyInsets() {
        View root = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        View appBar = findViewById(R.id.appBar);
        int left = root.getPaddingLeft(), top = root.getPaddingTop(), right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            // With a toolbar, its white background extends under the status bar.
            if (appBar != null) appBar.setPadding(0, bars.top, 0, 0);
            v.setPadding(left + bars.left, top + (appBar == null ? bars.top : 0), right + bars.right,
                    bottom + Math.max(bars.bottom, ime.bottom));
            return insets;
        });
    }

    protected void setupToolbar(CharSequence title, boolean showBack) {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(showBack);
        }
        if (showBack) toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    /** Shows or hides the loading bar (R.id.progress) if the layout has one. */
    protected void setLoading(boolean loading) {
        View progress = findViewById(R.id.progress);
        if (progress != null) progress.setVisibility(loading ? View.VISIBLE : View.INVISIBLE);
    }

    /** False once the screen is closing; callbacks that arrive late must do nothing. */
    protected boolean isAlive() {
        return !isFinishing() && !isDestroyed();
    }

    /** Shows the error; if the login is gone (or isn't a provider), goes back to the login screen. */
    protected void showError(ApiError error) {
        if (!isAlive()) return;
        if (error.isSessionExpired() || error.getKind() == ApiError.Kind.WRONG_ROLE) {
            goToLogin(error.getMessage());
            return;
        }
        showMessage(error.getMessage());
    }

    protected void showError(ApiError error, Runnable retry) {
        if (!isAlive()) return;
        if (error.isSessionExpired() || error.getKind() == ApiError.Kind.WRONG_ROLE) {
            goToLogin(error.getMessage());
            return;
        }
        Snackbar.make(findViewById(android.R.id.content), String.valueOf(error.getMessage()), Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.retry, v -> retry.run())
                .show();
    }

    protected void showMessage(String message) {
        if (!isAlive()) return;
        Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show();
    }

    protected void confirm(String title, String message, String yes, Runnable onYes) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Back", null)
                .setPositiveButton(yes, (d, w) -> onYes.run())
                .show();
    }

    protected void goToLogin(@Nullable String message) {
        Intent intent = new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        if (message != null) intent.putExtra(LoginActivity.EXTRA_MESSAGE, message);
        startActivity(intent);
        finish();
    }

    protected static String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
}
