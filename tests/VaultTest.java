package de.schleimos.tv;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

/** Standalone JVM smoke test. Never reads or writes real user data. */
public final class VaultTest {
    private static final String PASS = "Eine sehr große Bühne 42 🎬";
    private static final String JSON = "{\"config\":{\"motion\":true},\"library\":{\"watch\":["
            + "{\"title\":\"Grüße aus Köln 🎬\"}],\"scores\":{\"x\":4},\"seen\":[\"y\"]}}";

    private interface Operation { void run() throws GeneralSecurityException; }

    private static void rejected(String name, Operation op) {
        try {
            op.run();
            throw new AssertionError("Unexpected success: " + name);
        } catch (GeneralSecurityException expected) {
            // A corrupted or unsupported file must not return any result.
        }
    }

    private static String fill(int count, char value) {
        char[] chars = new char[count];
        Arrays.fill(chars, value);
        return new String(chars);
    }

    public static void main(String[] args) throws Exception {
        byte[] file = Vault.encrypt(JSON, PASS);
        if (file.length != JSON.getBytes(StandardCharsets.UTF_8).length + 48 ||
                !Arrays.equals(new byte[]{'S','L','M',1}, Arrays.copyOf(file, 4)) ||
                !JSON.equals(Vault.decrypt(file, PASS))) throw new AssertionError("Round trip");
        byte[] second = Vault.encrypt(JSON, PASS);
        if (Arrays.equals(Arrays.copyOfRange(file, 4, 20), Arrays.copyOfRange(second, 4, 20)) ||
                Arrays.equals(Arrays.copyOfRange(file, 20, 32), Arrays.copyOfRange(second, 20, 32)))
            throw new AssertionError("Expected new salt and nonce");
        System.out.println("OK  UTF-8 round trip, version 1 header, fresh salt and nonce");

        rejected("wrong passphrase", () -> Vault.decrypt(file, PASS + "x"));
        for (int position : new int[]{0, 3, 4, 20, 32, file.length - 1}) {
            byte[] changed = file.clone();
            changed[position] ^= 1;
            rejected("change at " + position, () -> Vault.decrypt(changed, PASS));
        }
        rejected("truncated", () -> Vault.decrypt(Arrays.copyOf(file, file.length - 1), PASS));
        rejected("appended", () -> Vault.decrypt(Arrays.copyOf(file, file.length + 1), PASS));
        rejected("empty", () -> Vault.decrypt(new byte[0], PASS));
        rejected("null", () -> Vault.decrypt(null, PASS));
        System.out.println("OK  rejected wrong password, damaged headers, payloads and tags");

        rejected("no password", () -> Vault.encrypt(JSON, null));
        rejected("short", () -> Vault.encrypt(JSON, fill(Vault.MIN_PASSWORD_LENGTH - 1, 'a')));
        rejected("long", () -> Vault.encrypt(JSON, fill(Vault.MAX_PASSWORD_LENGTH + 1, 'a')));
        rejected("space", () -> Vault.encrypt(JSON, fill(16, ' ')));
        rejected("unicode space", () -> Vault.encrypt(JSON, fill(16, '\u2003')));
        rejected("invalid passphrase text", () -> Vault.encrypt(JSON, PASS + '\uD800'));
        rejected("invalid JSON text", () -> Vault.encrypt(JSON + '\uDC00', PASS));
        rejected("empty JSON", () -> Vault.encrypt("", PASS));
        rejected("oversized file", () -> Vault.decrypt(new byte[Vault.MAX_FILE_BYTES + 1], PASS));
        rejected("oversized text", () -> Vault.encrypt(fill(Vault.MAX_JSON_BYTES + 1, 'x'), PASS));
        rejected("oversized UTF-8", () -> Vault.encrypt(fill(Vault.MAX_JSON_BYTES / 2 + 1, 'ä'), PASS));
        String max = "\"" + fill(Vault.MAX_JSON_BYTES - 2, 'x') + "\"";
        byte[] full = Vault.encrypt(max, PASS);
        if (full.length != Vault.MAX_FILE_BYTES || !max.equals(Vault.decrypt(full, PASS)))
            throw new AssertionError("Maximum length");
        System.out.println("OK  password and size limits, 2 MiB round trip");
    }
}
