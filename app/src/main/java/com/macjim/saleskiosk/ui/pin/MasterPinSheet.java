package com.macjim.saleskiosk.ui.pin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.common.NumPadView;

/** Master PIN gate. Wrong clears the dots and stays open. It does not unlock the kiosk. */
public class MasterPinSheet extends BaseSheet {

    public interface Host {
        void onMasterAccepted();
    }

    private PinViewModel model;
    private boolean handedOff;
    private View[] dots;
    private TextView error;
    private View storage;
    private View progress;
    private NumPadView pad;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_master_pin, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dots = new View[] {
                view.findViewById(R.id.master_dot_1),
                view.findViewById(R.id.master_dot_2),
                view.findViewById(R.id.master_dot_3),
                view.findViewById(R.id.master_dot_4)
        };
        error = view.findViewById(R.id.master_error);
        storage = view.findViewById(R.id.master_storage);
        progress = view.findViewById(R.id.master_progress);
        pad = view.findViewById(R.id.master_pad);
        view.findViewById(R.id.master_cancel).setOnClickListener(v -> dismiss());
        model = new ViewModelProvider(this, factory()).get(PinViewModel.class);
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                model.digit(digit);
            }

            @Override
            public void onClear() {
                model.clear();
            }

            @Override
            public void onBackspace() {
                model.backspace();
            }
        });
        model.ui().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(MasterPinUi ui) {
        if (ui == null || dots == null) {
            return;
        }
        for (int i = 0; i < dots.length; i++) {
            dots[i].setBackgroundResource(i < ui.filled ? R.drawable.pin_dot_filled : R.drawable.pin_dot_empty);
        }
        error.setVisibility(ui.error == null ? View.INVISIBLE : View.VISIBLE);
        storage.setVisibility(ui.storageError ? View.VISIBLE : View.GONE);
        progress.setVisibility(ui.checking ? View.VISIBLE : View.INVISIBLE);
        pad.setEnabled(!ui.checking);
        if (ui.accepted && !handedOff) {
            handedOff = true;
            Fragment parent = getParentFragment();
            dismiss();
            if (parent instanceof Host) {
                ((Host) parent).onMasterAccepted();
            }
        }
    }

    private ViewModelProvider.Factory factory() {
        return new ViewModelProvider.Factory() {
            @NonNull
            @Override
            public <T extends androidx.lifecycle.ViewModel> T create(@NonNull Class<T> modelClass) {
                return modelClass.cast(new PinViewModel(ServiceLocator.get().pins()));
            }
        };
    }
}
