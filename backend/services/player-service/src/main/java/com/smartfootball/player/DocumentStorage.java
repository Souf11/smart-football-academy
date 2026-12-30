package com.smartfootball.player;

import io.minio.*;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.smartfootball.common.tenant.TenantContext;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static com.smartfootball.player.PlayerDtos.*;

@Service
class DocumentStorage {
    private static final long MAX_SIZE = 20L * 1024 * 1024;
    private final MinioClient minio;
    private final MinioClient signer;
    private final String bucket;
    private final String antivirusHost;
    private final int antivirusPort;
    DocumentStorage(@Value("${sfa.storage.endpoint:http://localhost:9000}") String endpoint,
                    @Value("${sfa.storage.public-endpoint:${sfa.storage.endpoint:http://localhost:9000}}") String publicEndpoint,
                    @Value("${sfa.storage.region:us-east-1}") String region,
                    @Value("${sfa.storage.access-key:minioadmin}") String accessKey,
                    @Value("${sfa.storage.secret-key:minioadminpassword}") String secretKey,
                    @Value("${sfa.storage.documents-bucket:sfa-documents}") String bucket,
                    @Value("${sfa.antivirus.host:localhost}") String antivirusHost,
                    @Value("${sfa.antivirus.port:3310}") int antivirusPort) {
        this.minio = MinioClient.builder().endpoint(endpoint).region(region).credentials(accessKey, secretKey).build();
        this.signer = MinioClient.builder().endpoint(publicEndpoint).region(region).credentials(accessKey, secretKey).build();
        this.bucket = bucket; this.antivirusHost = antivirusHost; this.antivirusPort = antivirusPort;
    }
    DocumentInput upload(UUID playerId, String type, LocalDate expiresOn, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_SIZE) throw new IllegalArgumentException("Document must be between 1 byte and 20 MiB");
        try {
            byte[] bytes = file.getBytes();
            String mime = detect(bytes);
            scan(bytes);
            ensureBucket();
            String key = TenantContext.requireAcademyId() + "/players/" + playerId + "/" + UUID.randomUUID();
            minio.putObject(PutObjectArgs.builder().bucket(bucket).object(key).contentType(mime)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1).build());
            String original = file.getOriginalFilename();
            String name = original == null ? "document" : original.replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "");
            if (name.isBlank() || name.length() > 255) throw new IllegalArgumentException("Invalid document filename");
            return new DocumentInput(type, name, key, mime, bytes.length, expiresOn);
        } catch (IllegalArgumentException | ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Document storage is unavailable");
        }
    }
    String download(PlayerDocument document) {
        if (!document.getScanStatus().equals("CLEAN")) throw new ResponseStatusException(HttpStatus.CONFLICT, "Document has not passed antivirus scanning");
        if (!document.getStorageKey().startsWith(TenantContext.requireAcademyId() + "/"))
            throw new org.springframework.security.access.AccessDeniedException("Document belongs to another academy");
        try {
            return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.GET).bucket(bucket)
                    .object(document.getStorageKey()).expiry(5, TimeUnit.MINUTES)
                    .extraQueryParams(Map.of("response-content-disposition", "attachment")).build());
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Document storage is unavailable");
        }
    }
    void remove(String key) {
        try { minio.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build()); }
        catch (Exception ex) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Document storage cleanup is unavailable"); }
    }
    private void ensureBucket() throws Exception {
        if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            try { minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build()); }
            catch (ErrorResponseException ex) {
                if (!ex.errorResponse().code().equals("BucketAlreadyOwnedByYou")) throw ex;
            }
        }
    }
    private String detect(byte[] data) {
        if (data.length >= 5 && new String(data, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) return "application/pdf";
        if (data.length >= 3 && (data[0] & 255) == 255 && (data[1] & 255) == 216 && (data[2] & 255) == 255) return "image/jpeg";
        byte[] png = {(byte)137, 80, 78, 71, 13, 10, 26, 10};
        if (data.length >= 8 && java.util.Arrays.equals(java.util.Arrays.copyOf(data, 8), png)) return "image/png";
        throw new IllegalArgumentException("Only PDF, JPEG, and PNG documents are accepted; content must match the format");
    }
    private void scan(byte[] bytes) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(antivirusHost, antivirusPort), 3000);
            socket.setSoTimeout(15000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            for (int offset = 0; offset < bytes.length; offset += 8192) {
                int length = Math.min(8192, bytes.length - offset);
                out.writeInt(length); out.write(bytes, offset, length);
            }
            out.writeInt(0); out.flush();
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            int next;
            while (result.size() < 1024 && (next = socket.getInputStream().read()) > 0) result.write(next);
            String reply = result.toString(StandardCharsets.UTF_8);
            if (reply.contains(" FOUND")) throw new IllegalArgumentException("Document failed antivirus scanning");
            if (!reply.endsWith(" OK")) throw new IOException("Unexpected antivirus response");
        } catch (IllegalArgumentException ex) { throw ex; }
        catch (IOException ex) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Antivirus scanning is unavailable; upload was rejected"); }
    }
}
