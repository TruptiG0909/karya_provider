package com.truptighugase.karyaprovider.ui.services;

import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.IntentCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.truptighugase.karyaprovider.R;
import com.truptighugase.karyaprovider.data.ApiCallback;
import com.truptighugase.karyaprovider.data.ApiError;
import com.truptighugase.karyaprovider.data.repository.ProfileRepository;
import com.truptighugase.karyaprovider.data.repository.ServiceRepository;
import com.truptighugase.karyaprovider.data.repository.StorageRepository;
import com.truptighugase.karyaprovider.model.Category;
import com.truptighugase.karyaprovider.model.Profile;
import com.truptighugase.karyaprovider.model.ProviderService;
import com.truptighugase.karyaprovider.ui.common.BaseActivity;
import com.truptighugase.karyaprovider.util.Formats;

/**
 * Adds a service, or edits the one passed in EXTRA_SERVICE. The photo is uploaded to the "service-photos"
 * bucket and its path saved in providers.poster, the way the consumer app reads it.
 */
public class ServiceEditActivity extends BaseActivity {

    public static final String EXTRA_SERVICE = "service";

    private final ServiceRepository services = new ServiceRepository();
    private final StorageRepository storage = new StorageRepository();

    /** The service being edited, or null for a new one. */
    @Nullable
    private ProviderService original;
    @Nullable
    private Category category;
    @Nullable
    private Uri pickedPhoto;
    private boolean saving;

    private ImageView photo, photoPlaceholder;
    private MaterialButton photoButton, saveButton;
    private TextInputLayout categoryLayout, nameLayout, priceLayout, mobileLayout, locationLayout;
    private MaterialAutoCompleteTextView categoryInput;
    private TextInputEditText nameInput, priceInput, mobileInput, locationInput, aboutInput, experienceInput,
            hoursInput, languagesInput;
    private MaterialSwitch availableSwitch;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) return;
                pickedPhoto = uri;
                showPhoto(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_service_edit);
        original = IntentCompat.getSerializableExtra(getIntent(), EXTRA_SERVICE, ProviderService.class);
        setupToolbar(getString(original == null ? R.string.add_service : R.string.edit_service), true);

        photo = findViewById(R.id.photo);
        photoPlaceholder = findViewById(R.id.photoPlaceholder);
        photoButton = findViewById(R.id.photoButton);
        saveButton = findViewById(R.id.saveButton);
        categoryLayout = findViewById(R.id.categoryLayout);
        nameLayout = findViewById(R.id.nameLayout);
        priceLayout = findViewById(R.id.priceLayout);
        mobileLayout = findViewById(R.id.mobileLayout);
        locationLayout = findViewById(R.id.locationLayout);
        categoryInput = findViewById(R.id.categoryInput);
        nameInput = findViewById(R.id.nameInput);
        priceInput = findViewById(R.id.priceInput);
        mobileInput = findViewById(R.id.mobileInput);
        locationInput = findViewById(R.id.locationInput);
        aboutInput = findViewById(R.id.aboutInput);
        experienceInput = findViewById(R.id.experienceInput);
        hoursInput = findViewById(R.id.hoursInput);
        languagesInput = findViewById(R.id.languagesInput);
        availableSwitch = findViewById(R.id.availableSwitch);

        categoryInput.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, Category.ALL));
        categoryInput.setOnItemClickListener((parent, view, position, id) -> {
            category = Category.ALL.get(position);
            categoryLayout.setError(null);
            priceLayout.setHelperText("Usual price: " + Formats.money(category.usualPrice));
        });

        photoButton.setOnClickListener(v -> pickPhoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build()));
        saveButton.setOnClickListener(v -> save());

        if (original != null) {
            fill(original);
            saveButton.setText(R.string.save_changes);
        } else {
            prefillFromProfile();
        }
        if (savedInstanceState != null && savedInstanceState.getString("photo") != null) {
            pickedPhoto = Uri.parse(savedInstanceState.getString("photo"));
            showPhoto(pickedPhoto);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pickedPhoto != null) outState.putString("photo", pickedPhoto.toString());
    }

    private void fill(ProviderService s) {
        category = Category.find(s.serviceId);
        categoryInput.setText(category != null ? category.label() : s.service, false);
        nameInput.setText(s.name);
        priceInput.setText(String.valueOf(s.price));
        mobileInput.setText(s.mobileno);
        locationInput.setText(s.location);
        aboutInput.setText(s.about);
        experienceInput.setText(s.experience);
        hoursInput.setText(s.hours);
        languagesInput.setText(s.languages);
        availableSwitch.setChecked(s.available);
        if (s.hasPoster()) {
            photoPlaceholder.setVisibility(View.GONE);
            Glide.with(this).load(storage.servicePhotoUrl(s.poster)).centerCrop().into(photo);
            photoButton.setText(R.string.change_photo);
        }
    }

    private void showPhoto(Uri uri) {
        photoPlaceholder.setVisibility(View.GONE);
        Glide.with(this).load(uri).centerCrop().into(photo);
        photoButton.setText(R.string.change_photo);
    }

    /** A new service starts with the name and number from the provider's profile. */
    private void prefillFromProfile() {
        new ProfileRepository().getMyProfile(new ApiCallback<Profile>() {
            @Override
            public void onSuccess(Profile profile) {
                if (!isAlive()) return;
                if (text(nameInput).isEmpty()) nameInput.setText(profile.displayName());
                if (text(mobileInput).isEmpty()) mobileInput.setText(profile.mobileno);
            }

            @Override
            public void onError(ApiError error) {
                if (error.isSessionExpired()) showError(error);
            }
        });
    }

    private boolean validate() {
        for (TextInputLayout l : new TextInputLayout[]{categoryLayout, nameLayout, priceLayout, mobileLayout, locationLayout}) {
            l.setError(null);
        }
        if (category == null && original == null) {
            categoryLayout.setError("Choose the service you offer");
            categoryInput.requestFocus();
            return false;
        }
        if (text(nameInput).isEmpty()) return fail(nameLayout, nameInput, "Enter the name customers will see");
        if (!Formats.PRICE.matcher(text(priceInput)).matches()) return fail(priceLayout, priceInput, "Enter a price from ₹1 to ₹9,99,999");
        if (!Formats.MOBILE.matcher(text(mobileInput)).matches()) return fail(mobileLayout, mobileInput, "Enter a valid 10-digit mobile number");
        if (text(locationInput).isEmpty()) return fail(locationLayout, locationInput, "Enter the area you work in");
        return true;
    }

    private static boolean fail(TextInputLayout layout, TextInputEditText input, String message) {
        layout.setError(message);
        input.requestFocus();
        return false;
    }

    private void save() {
        if (saving || !validate()) return;
        ProviderService s = new ProviderService();
        if (original != null) {
            s.id = original.id;
            s.poster = original.poster;
            s.serviceId = original.serviceId;
            s.service = original.service;
        }
        if (category != null) {
            s.serviceId = category.id;
            s.service = category.title;
        }
        s.name = text(nameInput);
        s.price = Integer.parseInt(text(priceInput));
        s.mobileno = text(mobileInput);
        s.location = text(locationInput);
        s.about = text(aboutInput);
        s.experience = text(experienceInput);
        s.hours = text(hoursInput);
        s.languages = text(languagesInput);
        s.available = availableSwitch.isChecked();

        setSaving(true);
        services.saveService(this, s, pickedPhoto, new ApiCallback<ProviderService>() {
            @Override
            public void onSuccess(ProviderService saved) {
                if (!isAlive()) return;
                setSaving(false);
                Toast.makeText(ServiceEditActivity.this,
                        original == null ? "Service added. Customers can book it now." : "Changes saved",
                        Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setSaving(false);
                showError(error);
            }
        });
    }

    private void setSaving(boolean busy) {
        saving = busy;
        setLoading(busy);
        saveButton.setEnabled(!busy);
        photoButton.setEnabled(!busy);
        saveButton.setText(busy ? getString(R.string.saving)
                : getString(original == null ? R.string.save_service : R.string.save_changes));
        invalidateOptionsMenu();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (original != null) getMenuInflater().inflate(R.menu.menu_service_edit, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem delete = menu.findItem(R.id.action_delete);
        if (delete != null) delete.setEnabled(!saving);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_delete && original != null) {
            confirm("Delete service",
                    "Customers will no longer see " + original.service + " and its reviews will be deleted. "
                            + "Bookings you already have will stay.\n\nTo pause it instead, turn off \"Visible to customers\".",
                    "Delete", this::delete);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void delete() {
        if (original == null) return;
        setSaving(true);
        services.deleteService(original, new ApiCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isAlive()) return;
                Toast.makeText(ServiceEditActivity.this, "Service deleted",
                        Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(ApiError error) {
                if (!isAlive()) return;
                setSaving(false);
                showError(error);
            }
        });
    }
}
