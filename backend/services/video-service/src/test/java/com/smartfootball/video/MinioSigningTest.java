package com.smartfootball.video;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class MinioSigningTest {
    private MinioVideoStorage storage() {
        // The internal hostname deliberately cannot resolve; URL signing must stay offline.
        return new MinioVideoStorage("http://unresolvable-storage.internal:9000", "https://media.academy.example",
                "us-east-1", "example-access", "example-secret", "sfa-videos");
    }
    @Test void clientPartUrlsUsePublicHostAndPreserveMultipartSignatureParameters() {
        String url = storage().partUploadUrl("academy/team/video", "multipart-token", 2);
        assertThat(url).startsWith("https://media.academy.example/sfa-videos/academy/team/video?")
                .contains("uploadId=multipart-token", "partNumber=2", "X-Amz-Expires=900", "X-Amz-Signature=");
    }
    @Test void playbackUrlExpiresInFiveMinutesAndUsesInlineDisposition() {
        assertThat(storage().downloadUrl("academy/team/video"))
                .startsWith("https://media.academy.example/")
                .contains("X-Amz-Expires=300", "response-content-disposition=inline");
    }
}
