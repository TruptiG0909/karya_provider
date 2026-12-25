package com.truptighugase.karyaprovider.ui.common;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.truptighugase.karyaprovider.R;

/** Controls an included layout_empty_state: an empty list or an error, with an optional button. */
public final class EmptyState {

    private final View root;
    private final TextView title;
    private final TextView message;
    private final Button action;

    public EmptyState(Activity activity) {
        root = activity.findViewById(R.id.emptyState);
        title = activity.findViewById(R.id.emptyTitle);
        message = activity.findViewById(R.id.emptyMessage);
        action = activity.findViewById(R.id.emptyAction);
    }

    public void show(String titleText, String messageText, @Nullable String actionText, @Nullable Runnable onAction) {
        title.setText(titleText);
        message.setText(messageText);
        if (actionText != null && onAction != null) {
            action.setText(actionText);
            action.setOnClickListener(v -> onAction.run());
            action.setVisibility(View.VISIBLE);
        } else {
            action.setVisibility(View.GONE);
        }
        root.setVisibility(View.VISIBLE);
    }

    public void hide() {
        root.setVisibility(View.GONE);
    }
}
