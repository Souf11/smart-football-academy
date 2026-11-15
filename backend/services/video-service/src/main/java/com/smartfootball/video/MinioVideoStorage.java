package com.smartfootball.video;

import io.minio.*;
import io.minio.http.Method;
import java.io.InputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import java.util.Map;
import java.util.List;

@Component
class MinioVideoStorage implements VideoStorage {
    private final MinioClient client;
    private final MinioClient signer;
    private final String bucket;
    private final MultipartMinioClient multipart;
    MinioVideoStorage(@Value("${sfa.storage.endpoint:http://localhost:9000}") String endpoint,
                     @Value("${sfa.storage.public-endpoint:${sfa.storage.endpoint:http://localhost:9000}}") String publicEndpoint,
                     @Value("${sfa.storage.region:us-east-1}") String region,
                     @Value("${sfa.storage.access-key}") String access,
                     @Value("${sfa.storage.secret-key}") String secret,
                     @Value("${sfa.storage.bucket:sfa-videos}") String bucket) {
        var http = new okhttp3.OkHttpClient.Builder().connectTimeout(java.time.Duration.ofSeconds(3))
                .readTimeout(java.time.Duration.ofSeconds(30)).writeTimeout(java.time.Duration.ofSeconds(60)).build();
        this.client = MinioClient.builder().endpoint(endpoint).region(region).httpClient(http).credentials(access, secret).build();
        this.signer = MinioClient.builder().endpoint(publicEndpoint).region(region).httpClient(http).credentials(access, secret).build();
        this.multipart = new MultipartMinioClient(MinioAsyncClient.builder().endpoint(endpoint).region(region).httpClient(http).credentials(access, secret).build());
        this.bucket = bucket;
    }
    @Override public void put(String objectKey, InputStream input, long size, String contentType) {
        try {
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
                    .stream(input, size, -1).contentType(contentType).build());
        } catch (Exception ex) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Video storage is unavailable", ex);
        }
    }
    @Override public String downloadUrl(String objectKey) {
        try {
            return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET).bucket(bucket).object(objectKey).expiry(300)
                    .extraQueryParams(Map.of("response-content-disposition", "inline")).build());
        } catch (Exception ex) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Video storage is unavailable", ex);
        }
    }
    @Override public String uploadUrl(String objectKey, String contentType) {
        try {
            return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.PUT)
                    .bucket(bucket).object(objectKey).expiry(900)
                    .extraHeaders(Map.of("Content-Type", contentType)).build());
        } catch (Exception ex) { throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Video storage is unavailable", ex); }
    }
    @Override public void verify(String objectKey, long expectedBytes, String contentType) {
        try {
            var stat = client.statObject(StatObjectArgs.builder().bucket(bucket).object(objectKey).build());
            if (stat.size() != expectedBytes || !contentType.equals(stat.contentType()))
                throw new ResponseStatusException(org.springframework.http.HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Uploaded video size or MIME type differs from the upload declaration");
            try (var input = client.getObject(GetObjectArgs.builder().bucket(bucket).object(objectKey).offset(0L).length(12L).build())) {
                VideoService.validateSignature(input.readNBytes(12), contentType);
            }
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) { throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Unable to verify stored video", ex); }
    }
    @Override public void delete(String objectKey) {
        try { client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build()); }
        catch (Exception ex) { throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Unable to remove stored video", ex); }
    }
    @Override public String startMultipart(String objectKey, String contentType) {
        try { return multipart.start(bucket, objectKey, contentType); }
        catch (Exception ex) { throw unavailable(ex); }
    }
    @Override public String partUploadUrl(String objectKey, String uploadId, int partNumber) {
        try {
            return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.PUT)
                    .bucket(bucket).object(objectKey).expiry(900)
                    .extraQueryParams(Map.of("uploadId", uploadId, "partNumber", Integer.toString(partNumber))).build());
        } catch (Exception ex) { throw unavailable(ex); }
    }
    @Override public void completeMultipart(String objectKey, String uploadId, List<VideoDtos.PartETag> parts) {
        try { multipart.complete(bucket, objectKey, uploadId, parts); }
        catch (Exception ex) {
            // A successful object-store completion followed by an API crash must remain retryable.
            try { client.statObject(StatObjectArgs.builder().bucket(bucket).object(objectKey).build()); }
            catch (Exception absent) { throw unavailable(ex); }
        }
    }
    @Override public void abortMultipart(String objectKey, String uploadId) {
        try { multipart.abort(bucket, objectKey, uploadId); }
        catch (Exception ex) { throw unavailable(ex); }
    }
    private ResponseStatusException unavailable(Exception cause) {
        if (cause instanceof InterruptedException) Thread.currentThread().interrupt();
        return new ResponseStatusException(SERVICE_UNAVAILABLE, "Video storage is unavailable", cause);
    }
}
