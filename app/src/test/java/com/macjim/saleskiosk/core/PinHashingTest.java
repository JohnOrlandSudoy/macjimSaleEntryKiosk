package com.macjim.saleskiosk.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class PinHashingTest {

    @Test
    public void defaultsVerifyAndDiffer() {
        Hashing.PinHash system = Hashing.hashPin("1234");
        Hashing.PinHash master = Hashing.hashPin("9999");

        assertTrue(Hashing.verify("1234", system.saltB64, system.hashB64, system.iterations));
        assertTrue(Hashing.verify("9999", master.saltB64, master.hashB64, master.iterations));
        assertFalse(Hashing.verify("9999", system.saltB64, system.hashB64, system.iterations));
        assertFalse(Hashing.verify("1234", master.saltB64, master.hashB64, master.iterations));
        assertFalse(Hashing.verify("0000", system.saltB64, system.hashB64, system.iterations));
        assertNotEquals(system.hashB64, master.hashB64);
    }
}
