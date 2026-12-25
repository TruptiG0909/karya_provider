package com.truptighugase.karyaprovider.ui.common;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.truptighugase.karyaprovider.R;

/** Adds "label ........ value" rows (item_detail_row.xml) to a container. */
public final class DetailRows {

    private DetailRows() {
    }

    public static TextView add(ViewGroup container, String label, String value) {
        View row = LayoutInflater.from(container.getContext()).inflate(R.layout.item_detail_row, container, false);
        ((TextView) row.findViewById(R.id.rowLabel)).setText(label);
        TextView valueView = row.findViewById(R.id.rowValue);
        valueView.setText(value == null || value.isEmpty() ? "—" : value);
        container.addView(row);
        return valueView;
    }

    public static TextView addBold(ViewGroup container, String label, String value) {
        TextView v = add(container, label, value);
        v.setTypeface(v.getTypeface(), Typeface.BOLD);
        return v;
    }
}
