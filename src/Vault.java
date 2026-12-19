package de.schleimos.tv;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * In-memory, portable backup. Version 1 has a fixed work factor and a 32-byte
 * authenticated header (SLM, version, salt, nonce), then ciphertext and tag.
 * The caller validates the restored JSON schema before applying any changes.
 * Run on a worker thread. PBKDF2WithHmacSHA256 requires Android API 26+.
 */
final class Vault {
    private static final byte[] MAGIC = {'S', 'L', 'M', 1};
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16, NONCE_BYTES = 12, TAG_BYTES = 16;
    private static final int HEADER_BYTES = MAGIC.length + SALT_BYTES + NONCE_BYTES;
    static final int MIN_PASSWORD_LENGTH = 12, MAX_PASSWORD_LENGTH = 128;
    static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    static final int MAX_FILE_BYTES = MAX_JSON_BYTES + HEADER_BYTES + TAG_BYTES;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Vault() {}

    static byte[] encrypt(String json, String passphrase) throws GeneralSecurityException {
        if (json == null || json.length() > MAX_JSON_BYTES || !validText(json))
            throw new GeneralSecurityException("Invalid backup text");
        byte[] plain = json.getBytes(StandardCharsets.UTF_8);
        try {
            if (plain.length > MAX_JSON_BYTES)
                throw new GeneralSecurityException("Invalid backup size");
            byte[] salt = new byte[SALT_BYTES], nonce = new byte[NONCE_BYTES];
            RANDOM.nextBytes(salt);
            RANDOM.nextBytes(nonce);
            byte[] file = new byte[HEADER_BYTES + plain.length + TAG_BYTES];
            ByteBuffer.wrap(file).put(MAGIC).put(salt).put(nonce);
            Cipher cipher = prepare(Cipher.ENCRYPT_MODE, passphrase, file);
            cipher.doFinal(plain, 0, plain.length, file, HEADER_BYTES);
            return file;
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    static String decrypt(byte[] data, String passphrase) throws GeneralSecurityException {
        if (data == null || data.length <= HEADER_BYTES + TAG_BYTES ||
                data.length > MAX_FILE_BYTES || !Arrays.equals(MAGIC, Arrays.copyOf(data, MAGIC.length)))
            throw new GeneralSecurityException("Invalid backup");
        Cipher cipher = prepare(Cipher.DECRYPT_MODE, passphrase, data);
        byte[] plain = cipher.doFinal(data, HEADER_BYTES, data.length - HEADER_BYTES);
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(plain)).toString();
        } catch (CharacterCodingException e) {
            throw new GeneralSecurityException("Invalid backup");
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    // UTF-8 conversion silently replaces unpaired surrogates. Never alter a
    // user's settings or passphrase during a backup.
    private static boolean validText(String value) {
        boolean hasText = false;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) return false;
            if (!hasText && !Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) hasText = true;
            i += Character.charCount(cp);
        }
        return hasText;
    }

    private static Cipher prepare(int mode, String passphrase, byte[] file)
            throws GeneralSecurityException {
        if (passphrase == null || passphrase.length() < MIN_PASSWORD_LENGTH ||
                passphrase.length() > MAX_PASSWORD_LENGTH || !validText(passphrase))
            throw new GeneralSecurityException("Invalid passphrase");
        int nonceOffset = MAGIC.length + SALT_BYTES;
        byte[] salt = Arrays.copyOfRange(file, MAGIC.length, nonceOffset);
        char[] chars = passphrase.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, salt, ITERATIONS, 256);
        Arrays.fill(chars, '\0');
        byte[] key = null;
        try {
            key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BYTES * 8, file, nonceOffset, NONCE_BYTES));
            cipher.updateAAD(file, 0, HEADER_BYTES);
            return cipher;
        } finally {
            spec.clearPassword();
            if (key != null) Arrays.fill(key, (byte) 0);
        }
    }
}
