package com.smartfootball.medical;

import com.smartfootball.common.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class ClinicalTextConverterTest {
    private final ClinicalTextConverter converter = new ClinicalTextConverter("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=");
    @Test void randomizesCiphertextAndBindsItToTheAcademy() {
        UUID academy = UUID.randomUUID();
        String first = TenantContext.withTenant(academy, () -> converter.convertToDatabaseColumn("clinical detail"));
        String second = TenantContext.withTenant(academy, () -> converter.convertToDatabaseColumn("clinical detail"));
        assertThat(first).isNotEqualTo(second).doesNotContain("clinical");
        assertThat(TenantContext.withTenant(academy, () -> converter.convertToEntityAttribute(first))).isEqualTo("clinical detail");
        assertThatThrownBy(() -> TenantContext.withTenant(UUID.randomUUID(), () -> converter.convertToEntityAttribute(first))).isInstanceOf(IllegalStateException.class);
    }
    @Test void refusesAnAbsentOrIncorrectEncryptionKey() {
        assertThatThrownBy(() -> new ClinicalTextConverter("")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ClinicalTextConverter("not-base64")).isInstanceOf(IllegalStateException.class);
    }
}
