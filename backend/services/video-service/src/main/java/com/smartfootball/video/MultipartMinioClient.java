package com.smartfootball.video;

import com.google.common.collect.HashMultimap;
import io.minio.MinioAsyncClient;
import io.minio.messages.Part;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Exposes MinIO's supported S3 multipart primitives without buffering video parts in the API. */
class MultipartMinioClient extends MinioAsyncClient {
    MultipartMinioClient(MinioAsyncClient source) { super(source); }
    String start(String bucket, String key, String contentType) throws Exception {
        var headers = HashMultimap.<String, String>create(); headers.put("Content-Type", contentType);
        return createMultipartUploadAsync(bucket, null, key, headers, null).get(30, TimeUnit.SECONDS).result().uploadId();
    }
    void complete(String bucket, String key, String uploadId, List<VideoDtos.PartETag> etags) throws Exception {
        Part[] parts = etags.stream().map(p -> new Part(p.partNumber(), p.etag())).toArray(Part[]::new);
        completeMultipartUploadAsync(bucket, null, key, uploadId, parts, null, null).get(30, TimeUnit.SECONDS);
    }
    void abort(String bucket, String key, String uploadId) throws Exception {
        abortMultipartUploadAsync(bucket, null, key, uploadId, null, null).get(30, TimeUnit.SECONDS);
    }
}
