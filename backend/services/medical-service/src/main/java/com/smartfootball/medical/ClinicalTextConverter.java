package com.smartfootball.medical;

import com.smartfootball.common.tenant.TenantContext;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/** AES-256-GCM with tenant-bound associated data. The key is supplied by the deployment secret store. */
@Component @Converter
public class ClinicalTextConverter implements AttributeConverter<String, String> {
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();
    public ClinicalTextConverter(@Value("${sfa.medical.encryption-key:}") String configuredKey) {
        byte[] bytes;
        try { bytes = Base64.getDecoder().decode(configuredKey); }
        catch (IllegalArgumentException ex) { throw new IllegalStateException("SFA_MEDICAL_ENCRYPTION_KEY must be a base64-encoded 32-byte key"); }
        if (bytes.length != 32) throw new IllegalStateException("SFA_MEDICAL_ENCRYPTION_KEY must be a base64-encoded 32-byte key");
        key = new SecretKeySpec(bytes, "AES");
    }
    @Override public String convertToDatabaseColumn(String value) {
        if (value == null) return null;
        try {
            byte[] iv = new byte[12]; random.nextBytes(iv);
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, iv);
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return "v1:" + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (Exception ex) { throw new IllegalStateException("Clinical data encryption failed", ex); }
    }
    @Override public String convertToEntityAttribute(String value) {
        if (value == null) return null;
        try {
            if (!value.startsWith("v1:")) throw new IllegalArgumentException("Unsupported encrypted field version");
            byte[] encoded = Base64.getDecoder().decode(value.substring(3));
            ByteBuffer buffer = ByteBuffer.wrap(encoded);
            byte[] iv = new byte[12]; buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()]; buffer.get(encrypted);
            return new String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception ex) { throw new IllegalStateException("Clinical data decryption failed", ex); }
    }
    private Cipher cipher(int mode, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(128, iv));
        cipher.updateAAD(("smart-football-medical:" + TenantContext.requireAcademyId()).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
