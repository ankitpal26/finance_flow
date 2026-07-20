package com.financeflow.tracker.notification.infrastructure;

import com.financeflow.tracker.notification.configuration.PhoneEncryptionProperties;
import org.springframework.stereotype.Service;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class PhoneEncryptionService {
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final PhoneEncryptionProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public PhoneEncryptionService(PhoneEncryptionProperties properties) {
        this.properties = properties;
    }

    public EncryptedPhone encrypt(String rawPhoneNumber) {
        String e164 = PhoneNumberNormalizer.normalizeE164(rawPhoneNumber);
        byte[] nonce = new byte[NONCE_BYTES];
        secureRandom.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(encryptionKey(), "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            byte[] ciphertext = cipher.doFinal(e164.getBytes(StandardCharsets.UTF_8));
            String encoded = "v1:"
                    + Base64.getEncoder().encodeToString(nonce)
                    + ":"
                    + Base64.getEncoder().encodeToString(ciphertext);
            return new EncryptedPhone(encoded, lookupHash(e164), PhoneNumberNormalizer.last4(e164));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Phone encryption failed.", exception);
        }
    }

    public String decrypt(String encoded) {
        if (encoded == null || !encoded.startsWith("v1:")) {
            throw new IllegalStateException("Phone ciphertext is malformed.");
        }
        String[] parts = encoded.split(":", 3);
        if (parts.length != 3) {
            throw new IllegalStateException("Phone ciphertext is malformed.");
        }
        try {
            byte[] nonce = Base64.getDecoder().decode(parts[1]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[2]);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(encryptionKey(), "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            return PhoneNumberNormalizer.normalizeE164(new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8));
        } catch (AEADBadTagException exception) {
            throw new IllegalStateException("Phone ciphertext authentication failed.", exception);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Phone decryption failed.", exception);
        }
    }

    public String lookupHash(String rawPhoneNumber) {
        String e164 = PhoneNumberNormalizer.normalizeE164(rawPhoneNumber);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey(), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(e164.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Phone lookup hash failed.", exception);
        }
    }

    private byte[] encryptionKey() {
        byte[] decoded = decodeRequired(properties.phoneEncryptionKey(), "FINANCE_PHONE_ENCRYPTION_KEY");
        if (decoded.length != 32) {
            throw new IllegalStateException("FINANCE_PHONE_ENCRYPTION_KEY must decode to 32 bytes.");
        }
        return decoded;
    }

    private byte[] hmacKey() {
        return decodeRequired(properties.phoneLookupHmacKey(), "FINANCE_PHONE_LOOKUP_HMAC_KEY");
    }

    private byte[] decodeRequired(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is required.");
        }
        try {
            return Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(name + " must be base64 encoded.", exception);
        }
    }

    public record EncryptedPhone(String ciphertext, String lookupHash, String last4) {}
}
