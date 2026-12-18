package org.dreamwork.tools.subtitles.finder.util;

import org.dreamwork.util.StringUtil;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;

/**
 * 用户密码的 PBKDF2 哈希工具，存储格式为 {@code iterations:salt:hash}。
 */
public final class PasswordHelper {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 120_000;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom ();

    private PasswordHelper () {
    }

    public static String hash (String password) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes (salt);
        return encode (ITERATIONS, salt, derive (password, salt, ITERATIONS));
    }

    public static boolean matches (String password, String encoded) {
        if (StringUtil.isEmpty (encoded)) {
            return false;
        }
        try {
            String[] parts = encoded.split (":");
            if (parts.length != 3) {
                return false;
            }
            int iterations = Integer.parseInt (parts[0]);
            byte[] salt = Base64.getDecoder ().decode (parts[1]);
            byte[] expected = Base64.getDecoder ().decode (parts[2]);
            return MessageDigest.isEqual (expected, derive (password, salt, iterations));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static byte[] derive (String password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec (password.toCharArray (), salt, iterations, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance (ALGORITHM).generateSecret (spec).getEncoded ();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException ex) {
            throw new IllegalStateException (ex);
        } finally {
            spec.clearPassword ();
        }
    }

    private static String encode (int iterations, byte[] salt, byte[] hash) {
        Base64.Encoder encoder = Base64.getEncoder ();
        return iterations + ":" + encoder.encodeToString (salt) + ":" + encoder.encodeToString (hash);
    }
}
