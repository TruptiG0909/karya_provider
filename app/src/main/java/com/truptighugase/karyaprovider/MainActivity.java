package com.truptighugase.karyaprovider;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.AuthRepository;
import com.truptighugase.karyaprovider.model.Profile;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.ui.dashboard.DashboardActivity;

/**
 * Launcher. Checks the saved login (renewing the token and re-reading the role from public.profiles)
 * and opens the dashboard, or the login screen.
 */
public class MainActivity extends BaseActivity {

    private final AuthRepository auth = new AuthRepository();
    private View progress;
    private TextView errorText;
    private View retryButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        progress = findViewById(R.id.progress);
        errorText = findViewById(R.id.errorText);
        retryButton = findViewById(R.id.retryButton);
        retryButton.setOnClickListener(v -> route());
        route();
    }

    private void route() {
        if (!auth.isSignedIn()) {
            goToLogin(null);
            return;
        }
        progress.setVisibility(View.VISIBLE);
        errorText.setVisibility(View.GONE);
        retryButton.setVisibility(View.GONE);
        auth.verifySession(new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile profile) {
                if (!isAlive()) return;
                startActivity(new Intent(MainActivity.this, DashboardActivity.class));
                finish();
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                if (error.getKind() == ApiError.Kind.NETWORK || error.getKind() == ApiError.Kind.SERVER) {
                    // Keep the login; let the user try again when back online.
                    progress.setVisibility(View.GONE);
                    errorText.setText(error.getMessage());
                    errorText.setVisibility(View.VISIBLE);
                    retryButton.setVisibility(View.VISIBLE);
                } else {
                    goToLogin(error.isSessionExpired() ? null : error.getMessage());
                }
            }
        });
    }
}
