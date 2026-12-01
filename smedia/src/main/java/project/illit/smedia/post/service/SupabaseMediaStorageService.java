package project.illit.smedia.post.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;
import project.illit.smedia.common.exception.AppException;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.post.dto.MediaUploadResponse;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class SupabaseMediaStorageService implements MediaStorageService {

    private static final Map<String, String> ALLOWED_MIME_TO_EXT = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/gif", "gif",
            "video/mp4", "mp4",
            "video/webm", "webm"
    );

    private static final Set<String> ALLOWED_FOLDERS = Set.of(
            "posts",
            "avatars",
            "banners",
            "fan-letters",
            "livestreams"
    );

    private final String supabaseUrl;
    private final String serviceRoleKey;
    private final String bucket;
    private final long maxFileSizeBytes;
    private final RestClient restClient;
    private volatile boolean bucketEnsured = false;

    public SupabaseMediaStorageService(
            @Value("${app.storage.supabase.url:}") String supabaseUrl,
            @Value("${app.storage.supabase.service-role-key:}") String serviceRoleKey,
            @Value("${app.storage.supabase.bucket:smedia-media}") String bucket,
            @Value("${app.storage.max-file-size-bytes:10485760}") long maxFileSizeBytes
    ) {
        this.supabaseUrl = supabaseUrl != null ? supabaseUrl.trim().replaceAll("/+$", "") : "";
        this.serviceRoleKey = serviceRoleKey != null ? serviceRoleKey.trim() : "";
        this.bucket = (bucket != null && !bucket.isBlank()) ? bucket.trim() : "smedia-media";
        this.maxFileSizeBytes = maxFileSizeBytes;
        this.restClient = RestClient.create();
    }

    @Override
    public MediaUploadResponse upload(MultipartFile file, String folder, Integer uploaderUserId) {
        validateFile(file);
        String sanitizedFolder = sanitizeFolder(folder);

        if (supabaseUrl.isBlank() || serviceRoleKey.isBlank()) {
            throw new BadRequestException(
                    "Supabase Storage is not configured yet. Set app.storage.supabase.url and service-role-key in application-dev.yaml, or attach external media URLs directly."
            );
        }

        byte[] payload;
        try {
            payload = file.getBytes();
        } catch (IOException ex) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read uploaded file bytes");
        }

        String contentType = normalizeMimeType(file.getContentType());
        payload = stripExifIfRasterImage(payload, contentType);
        String ext = ALLOWED_MIME_TO_EXT.get(contentType);
        String fileName = UUID.randomUUID() + "." + ext;
        String objectPath = sanitizedFolder + "/" + uploaderUserId + "/" + fileName;

        ensurePublicBucket();

        String uploadEndpoint = supabaseUrl + "/storage/v1/object/" + bucket + "/" + objectPath;
        try {
            restClient.post()
                    .uri(uploadEndpoint)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                    .header("apikey", serviceRoleKey)
                    .header("x-upsert", "false")
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new AppException(HttpStatus.BAD_GATEWAY, "Failed to upload media to Supabase Storage");
        }

        String publicUrl = supabaseUrl + "/storage/v1/object/public/" + bucket + "/" + objectPath;
        return new MediaUploadResponse(publicUrl, fileName, contentType, file.getSize(), bucket);
    }

    private void ensurePublicBucket() {
        if (bucketEnsured || supabaseUrl.isBlank() || serviceRoleKey.isBlank()) {
            return;
        }
        synchronized (this) {
            if (bucketEnsured) {
                return;
            }
            try {
                restClient.put()
                        .uri(supabaseUrl + "/storage/v1/bucket/" + bucket)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                        .header("apikey", serviceRoleKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("public", true))
                        .retrieve()
                        .toBodilessEntity();
                bucketEnsured = true;
                return;
            } catch (Exception ignored) {
                // Bucket may not exist yet; attempt to create it below
            }
            try {
                restClient.post()
                        .uri(supabaseUrl + "/storage/v1/bucket")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                        .header("apikey", serviceRoleKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("id", bucket, "name", bucket, "public", true))
                        .retrieve()
                        .toBodilessEntity();
                bucketEnsured = true;
            } catch (Exception ignored) {
                // Non-fatal: proceed to upload attempt
            }
        }
    }

    @Override
    public void deleteByPublicUrl(String publicUrl) {
        if (publicUrl == null || publicUrl.isBlank() || supabaseUrl.isBlank() || serviceRoleKey.isBlank()) {
            return;
        }
        String trimmed = publicUrl.trim();
        String prefix = supabaseUrl + "/storage/v1/object/public/" + bucket + "/";
        if (!trimmed.startsWith(prefix)) {
            return;
        }
        String objectPath = trimmed.substring(prefix.length());
        if (objectPath.isBlank()) {
            return;
        }
        String deleteEndpoint = supabaseUrl + "/storage/v1/object/" + bucket + "/" + objectPath;
        try {
            restClient.delete()
                    .uri(deleteEndpoint)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                    .header("apikey", serviceRoleKey)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
            // Storage cleanup failure should not block database management operations
        }
    }

    void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file must not be empty");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BadRequestException("File exceeds maximum allowed size of " + (maxFileSizeBytes / (1024 * 1024)) + " MB");
        }
        String contentType = normalizeMimeType(file.getContentType());
        if (contentType == null || !ALLOWED_MIME_TO_EXT.containsKey(contentType)) {
            throw new BadRequestException(
                    "Unsupported file type. Allowed types: JPEG, PNG, WEBP, GIF, MP4, WEBM"
            );
        }
        byte[] header = readHeaderBytes(file, 16);
        if (!matchesMagicBytes(header, contentType)) {
            throw new BadRequestException("File content does not match declared media type");
        }
    }

    private byte[] readHeaderBytes(MultipartFile file, int count) {
        try (InputStream is = file.getInputStream()) {
            byte[] buf = new byte[count];
            int totalRead = 0;
            while (totalRead < count) {
                int r = is.read(buf, totalRead, count - totalRead);
                if (r < 0) break;
                totalRead += r;
            }
            return Arrays.copyOf(buf, totalRead);
        } catch (IOException ex) {
            throw new BadRequestException("Unable to inspect uploaded file header");
        }
    }

    boolean matchesMagicBytes(byte[] header, String contentType) {
        if (header == null || header.length < 4) {
            return false;
        }
        return switch (contentType) {
            case "image/jpeg" -> (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8
                    && (header[2] & 0xFF) == 0xFF;
            case "image/png" -> header.length >= 8
                    && (header[0] & 0xFF) == 0x89
                    && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47
                    && header[4] == 0x0D && header[5] == 0x0A && header[6] == 0x1A && header[7] == 0x0A;
            case "image/webp" -> header.length >= 12
                    && "RIFF".equals(new String(header, 0, 4, StandardCharsets.US_ASCII))
                    && "WEBP".equals(new String(header, 8, 4, StandardCharsets.US_ASCII));
            case "image/gif" -> header.length >= 6
                    && ("GIF87a".equals(new String(header, 0, 6, StandardCharsets.US_ASCII))
                    || "GIF89a".equals(new String(header, 0, 6, StandardCharsets.US_ASCII)));
            case "video/mp4" -> header.length >= 8
                    && "ftyp".equals(new String(header, 4, 4, StandardCharsets.US_ASCII));
            case "video/webm" -> (header[0] & 0xFF) == 0x1A
                    && (header[1] & 0xFF) == 0x45
                    && (header[2] & 0xFF) == 0xDF
                    && (header[3] & 0xFF) == 0xA3;
            default -> false;
        };
    }

    private byte[] stripExifIfRasterImage(byte[] payload, String contentType) {
        if (!"image/jpeg".equals(contentType) && !"image/png".equals(contentType)) {
            return payload;
        }
        String format = "image/jpeg".equals(contentType) ? "jpg" : "png";
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(payload));
            if (image == null) {
                throw new BadRequestException("Corrupted or invalid image file");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, format, out)) {
                return payload;
            }
            return out.toByteArray();
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new BadRequestException("Unable to process uploaded image");
        }
    }

    private String normalizeMimeType(String rawContentType) {
        if (rawContentType == null || rawContentType.isBlank()) {
            return null;
        }
        int semicolonIdx = rawContentType.indexOf(';');
        String base = semicolonIdx >= 0 ? rawContentType.substring(0, semicolonIdx) : rawContentType;
        return base.trim().toLowerCase();
    }

    String sanitizeFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "posts";
        }
        String normalized = folder.trim().toLowerCase();
        if (!ALLOWED_FOLDERS.contains(normalized)) {
            throw new BadRequestException("Invalid upload folder. Allowed values: posts, avatars, banners, fan-letters, livestreams");
        }
        return normalized;
    }
}
