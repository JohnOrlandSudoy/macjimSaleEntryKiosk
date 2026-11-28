package com.macjim.saleskiosk.ui.lock;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.repo.PinRepository;

/** Four-digit system PIN. Submits itself on the fourth digit. */
public class LockViewModel extends ViewModel {

    private final PinRepository pins;
    private final StringBuilder digits = new StringBuilder();
    private LockUi state = LockUi.empty();
    private final MutableLiveData<LockUi> ui = new MutableLiveData<>(state);
    private boolean checking;

    public LockViewModel(PinRepository pins) {
        this.pins = pins;
    }

    public LiveData<LockUi> ui() {
        return ui;
    }

    public LockUi state() {
        return state;
    }

    public void start() {
        pins.probe(result -> {
            if (!result.isOk()) {
                publish(state.filled, null, false, true, false);
            }
        });
    }

    public void digit(char digit) {
        if (checking || state.unlocked) {
            return;
        }
        if (digit < '0' || digit > '9' || digits.length() >= 4) {
            return;
        }
        digits.append(digit);
        publish(digits.length(), null, false, state.storageError, false);
        if (digits.length() == 4) {
            submit();
        }
    }

    public void backspace() {
        if (checking || digits.length() == 0) {
            return;
        }
        digits.deleteCharAt(digits.length() - 1);
        publish(digits.length(), null, false, state.storageError, false);
    }

    public void clear() {
        if (checking) {
            return;
        }
        digits.setLength(0);
        publish(0, null, false, state.storageError, false);
    }

    private void submit() {
        checking = true;
        String pin = digits.toString();
        publish(digits.length(), null, true, state.storageError, false);
        pins.verifySystem(pin, this::onVerified);
    }

    private void onVerified(Result<Boolean> result) {
        checking = false;
        digits.setLength(0);
        if (!result.isOk()) {
            publish(0, null, false, true, false);
            return;
        }
        if (Boolean.TRUE.equals(result.value)) {
            publish(0, null, false, false, true);
            return;
        }
        publish(0, "Wrong PIN", false, state.storageError, false, state.shakes + 1);
    }

    private void publish(int filled, String error, boolean busy, boolean storageError, boolean unlocked) {
        publish(filled, error, busy, storageError, unlocked, state.shakes);
    }

    private void publish(int filled, String error, boolean busy, boolean storageError,
                         boolean unlocked, int shakes) {
        state = new LockUi(filled, error, busy, storageError, unlocked, shakes);
        try {
            ui.postValue(state);
        } catch (RuntimeException ignored) {
            // Desktop unit tests have no Android main looper. They read state().
        }
    }
}
