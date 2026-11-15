package com.smartfootball.player;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import com.smartfootball.common.tenant.TenantContext;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class DocumentStorageTest {
    private final DocumentStorage storage = new DocumentStorage("http://localhost:9000", "http://localhost:9000", "us-east-1", "test-key", "test-secret", "documents", "127.0.0.1", 1);
    @Test void rejectsDisguisedContentBeforeSendingItToStorage() {
        MockMultipartFile file = new MockMultipartFile("file", "identity.pdf", "application/pdf", "<script>bad</script>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> storage.upload(UUID.randomUUID(), "IDENTITY", null, file)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("content must match");
    }
    @Test void rejectsUploadsWhenAntivirusIsUnavailable() {
        MockMultipartFile file = new MockMultipartFile("file", "license.pdf", "application/pdf", "%PDF-1.7\nexample".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> storage.upload(UUID.randomUUID(), "LICENSE", null, file)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("Antivirus scanning is unavailable");
    }
    private DocumentStorage offlineSigner() {
        // Neither endpoint has a running server; signing must not fetch a storage region.
        return new DocumentStorage("http://unresolvable-storage.invalid:9000", "http://localhost:19154", "us-east-1",
                "synthetic-access", "synthetic-secret", "sfa-documents", "127.0.0.1", 1);
    }
    private PlayerDocument document(UUID academy) {
        PlayerDocument document = new PlayerDocument();
        document.setStorageKey(academy + "/players/" + UUID.randomUUID() + "/license");
        document.setScanStatus("CLEAN");
        return document;
    }
    @Test void signedDownloadsUseTheBrowserEndpointAndExpireInFiveMinutesWithoutNetworkAccess() {
        UUID academy = UUID.randomUUID();
        PlayerDocument document = document(academy);
        String url = TenantContext.withTenant(academy, () -> offlineSigner().download(document));
        URI parsed = URI.create(url);
        assertThat(parsed.getHost()).isEqualTo("localhost");
        assertThat(parsed.getPort()).isEqualTo(19154);
        assertThat(parsed.getPath()).isEqualTo("/sfa-documents/" + document.getStorageKey());
        assertThat(parsed.getRawQuery()).contains("X-Amz-Expires=300", "X-Amz-Signature=", "response-content-disposition=attachment");
        assertThat(url).doesNotContain("unresolvable-storage", "synthetic-secret");
    }
    @Test void publicSigningRetainsTheAcademyAndAntivirusGuards() {
        UUID academy = UUID.randomUUID();
        PlayerDocument document = document(academy);
        DocumentStorage signer = offlineSigner();
        TenantContext.runAs(UUID.randomUUID(), () -> assertThatThrownBy(() -> signer.download(document))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class));
        document.setScanStatus("PENDING_SCAN");
        TenantContext.runAs(academy, () -> assertThatThrownBy(() -> signer.download(document))
                .isInstanceOfSatisfying(org.springframework.web.server.ResponseStatusException.class,
                        failure -> assertThat(failure.getStatusCode().value()).isEqualTo(409)));
    }
}
