package com.macjim.saleskiosk.ui.pin;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.repo.PinRepository;

/** Master PIN. The fourth digit submits. A wrong code clears and stays on the sheet. */
public class PinViewModel extends ViewModel {

    static final String WRONG = "Wrong master PIN";

    private final PinRepository pins;
    private final StringBuilder digits = new StringBuilder();
    private MasterPinUi state = MasterPinUi.empty();
    private final MutableLiveData<MasterPinUi> ui = new MutableLiveData<>(state);
    private boolean checking;

    public PinViewModel(PinRepository pins) {
        this.pins = pins;
    }

    public LiveData<MasterPinUi> ui() {
        return ui;
    }

    public MasterPinUi state() {
        return state;
    }

    public void digit(char digit) {
        if (checking || state.accepted) {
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
        if (checking || state.accepted || digits.length() == 0) {
            return;
        }
        digits.deleteCharAt(digits.length() - 1);
        publish(digits.length(), null, false, state.storageError, false);
    }

    public void clear() {
        if (checking || state.accepted) {
            return;
        }
        digits.setLength(0);
        publish(0, null, false, state.storageError, false);
    }

    private void submit() {
        checking = true;
        String pin = digits.toString();
        publish(digits.length(), null, true, state.storageError, false);
        pins.verifyMaster(pin, this::onVerified);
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
        publish(0, WRONG, false, state.storageError, false, state.shakes + 1);
    }

    private void publish(int filled, String error, boolean checkingNow, boolean storageError, boolean accepted) {
        publish(filled, error, checkingNow, storageError, accepted, state.shakes);
    }

    private void publish(int filled, String error, boolean checkingNow, boolean storageError,
                         boolean accepted, int shakes) {
        state = new MasterPinUi(filled, error, checkingNow, storageError, accepted, shakes);
        try {
            ui.postValue(state);
        } catch (RuntimeException ignored) {
            // Desktop unit tests have no Android main looper. They read state().
        }
    }
}
