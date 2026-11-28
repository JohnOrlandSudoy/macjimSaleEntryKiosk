package com.macjim.saleskiosk.ui.pin;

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

public class PinViewModelTest {

    private PinRepository pins;
    private PinViewModel model;

    @Before
    public void setUp() {
        pins = org.mockito.Mockito.mock(PinRepository.class);
        model = new PinViewModel(pins);
        doAnswer(invocation -> {
            String pin = invocation.getArgument(0);
            PinRepository.Callback callback = invocation.getArgument(1);
            callback.onResult(Result.ok("9999".equals(pin)));
            return null;
        }).when(pins).verifyMaster(anyString(), any());
    }

    @Test
    public void masterPinOpensTheNextSheet() {
        model.digit('9');
        model.digit('9');
        model.digit('9');
        verify(pins, never()).verifyMaster(anyString(), any());
        model.digit('9');
        assertTrue(model.state().accepted);
        assertEquals(0, model.state().filled);
        assertNull(model.state().error);
    }

    @Test
    public void wrongMasterPinClearsAndStaysOpen() {
        enter("1234");
        assertFalse(model.state().accepted);
        assertEquals(0, model.state().filled);
        assertEquals("Wrong master PIN", model.state().error);
        enter("0000");
        assertFalse(model.state().accepted);
        assertEquals("Wrong master PIN", model.state().error);
        enter("9999");
        assertTrue(model.state().accepted);
    }

    private void enter(String pin) {
        for (int i = 0; i < pin.length(); i++) {
            model.digit(pin.charAt(i));
        }
    }
}
