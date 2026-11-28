package com.macjim.saleskiosk.ui.lock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.repo.PinRepository;

import org.junit.Before;
import org.junit.Test;

public class LockViewModelTest {

    private PinRepository pins;
    private LockViewModel model;

    @Before
    public void setUp() {
        pins = org.mockito.Mockito.mock(PinRepository.class);
        model = new LockViewModel(pins);
    }

    @Test
    public void fourthDigitSubmitsAndUnlocks() {
        answer("1234", Result.ok(true));
        model.digit('1');
        model.digit('2');
        model.digit('3');
        assertEquals(3, model.state().filled);
        verify(pins, never()).verifySystem(anyString(), any());
        model.digit('4');
        assertTrue(model.state().unlocked);
        assertEquals(0, model.state().filled);
    }

    @Test
    public void wrongPinClearsAndStaysLocked() {
        answer("9999", Result.ok(false));
        model.digit('9');
        model.digit('9');
        model.digit('9');
        model.digit('9');
        assertFalse(model.state().unlocked);
        assertEquals(0, model.state().filled);
        assertEquals("Wrong PIN", model.state().error);
        assertEquals(1, model.state().shakes);
    }

    @Test
    public void repeatedWrongPinsDoNotLockOut() {
        doAnswer(invocation -> {
            String pin = invocation.getArgument(0);
            PinRepository.Callback callback = invocation.getArgument(1);
            callback.onResult(Result.ok("1234".equals(pin)));
            return null;
        }).when(pins).verifySystem(anyString(), any());
        for (int attempt = 0; attempt < 5; attempt++) {
            model.digit('9');
            model.digit('9');
            model.digit('9');
            model.digit('9');
            assertFalse(model.state().unlocked);
            assertEquals("Wrong PIN", model.state().error);
        }
        model.digit('1');
        model.digit('2');
        model.digit('3');
        model.digit('4');
        assertTrue(model.state().unlocked);
    }

    @Test
    public void clearAndBackspaceRemoveDigits() {
        model.digit('1');
        model.digit('2');
        model.backspace();
        assertEquals(1, model.state().filled);
        model.clear();
        assertEquals(0, model.state().filled);
        assertNull(model.state().error);
        verify(pins, never()).verifySystem(anyString(), any());
    }

    @Test
    public void storageErrorKeepsTheLockUp() {
        answer("1234", Result.fail(PinRepository.STORAGE));
        model.digit('1');
        model.digit('2');
        model.digit('3');
        model.digit('4');
        assertTrue(model.state().storageError);
        assertFalse(model.state().unlocked);
        assertNull(model.state().error);
    }

    private void answer(String pin, Result<Boolean> result) {
        doAnswer(invocation -> {
            PinRepository.Callback callback = invocation.getArgument(1);
            callback.onResult(result);
            return null;
        }).when(pins).verifySystem(org.mockito.ArgumentMatchers.eq(pin), any());
    }
}
