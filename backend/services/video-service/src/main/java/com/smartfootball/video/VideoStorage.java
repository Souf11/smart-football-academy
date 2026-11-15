package com.smartfootball.video;

import java.io.InputStream;
import java.util.List;

public interface VideoStorage {
    void put(String objectKey, InputStream input, long size, String contentType);
    String downloadUrl(String objectKey);
    String uploadUrl(String objectKey, String contentType);
    void verify(String objectKey, long expectedBytes, String contentType);
    void delete(String objectKey);
    String startMultipart(String objectKey, String contentType);
    String partUploadUrl(String objectKey, String uploadId, int partNumber);
    void completeMultipart(String objectKey, String uploadId, List<VideoDtos.PartETag> parts);
    void abortMultipart(String objectKey, String uploadId);
}
