package com.macjim.saleskiosk.core;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PBKDF2 PIN hashes. The PIN itself is never stored. */
public final class Hashing {

    public static final int ITERATIONS = 120_000;
    public static final int SALT_BYTES = 16;
    public static final int KEY_BITS = 256;

    private static final SecureRandom RANDOM = new SecureRandom();

    private Hashing() {
    }

    public static final class PinHash {
        public final String saltB64;
        public final String hashB64;
        public final int iterations;

        public PinHash(String saltB64, String hashB64, int iterations) {
            this.saltB64 = saltB64;
            this.hashB64 = hashB64;
            this.iterations = iterations;
        }
    }

    public static PinHash hashPin(String pin) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] hash = pbkdf2(pin, salt, ITERATIONS);
        return new PinHash(b64(salt), b64(hash), ITERATIONS);
    }

    public static boolean verify(String pin, String saltB64, String hashB64, int iterations) {
        byte[] expected = Base64.getDecoder().decode(hashB64);
        byte[] actual = pbkdf2(pin, Base64.getDecoder().decode(saltB64), iterations);
        return MessageDigest.isEqual(expected, actual);
    }

    private static byte[] pbkdf2(String pin, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PIN hash failed", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }
}
