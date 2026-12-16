package com.codeleap.user.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.PutObjectRequest;
import com.codeleap.common.BizException;
import com.codeleap.user.config.AliyunOssProperties;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/** 头像对象存储。文件名由服务端生成，只接受通过文件头验证的常见位图格式。 */
@Service
public class AvatarStorageService {

    private static final Logger log = LoggerFactory.getLogger(AvatarStorageService.class);

    private final AliyunOssProperties properties;
    private OSS client;
    private String publicBaseUrl;

    public AvatarStorageService(AliyunOssProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void initialize() {
        if (!configured()) {
            return;
        }
        String endpoint = stripTrailingSlash(uploadEndpoint());
        client = new OSSClientBuilder().build(endpoint,
            properties.getAccessKeyId().trim(), properties.getAccessKeySecret().trim());
        publicBaseUrl = StringUtils.hasText(properties.getPublicBaseUrl())
            ? stripTrailingSlash(properties.getPublicBaseUrl().trim())
            : "https://" + properties.getBucket().trim() + "." + endpoint.replaceFirst("^https?://", "");
    }

    public StoredAvatar store(Long userId, MultipartFile file) {
        if (client == null) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "头像存储尚未配置");
        }
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的头像");
        }
        if (file.getSize() > properties.getMaxAvatarBytes()) {
            throw new BizException("头像文件不能超过 " + properties.getMaxAvatarBytes() / 1024 / 1024 + "MB");
        }

        ImageType type;
        try (InputStream input = file.getInputStream()) {
            type = detectImage(input.readNBytes(16));
        } catch (IOException e) {
            throw new BizException("读取头像文件失败");
        }
        if (type == null) {
            throw new BizException("仅支持 JPEG、PNG、GIF、WebP、BMP 和 AVIF 图片");
        }

        String key = "avatars/" + userId + "/" + UUID.randomUUID().toString().replace("-", "") + "." + type.extension();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType(type.contentType());
        metadata.setContentLength(file.getSize());
        metadata.setCacheControl("public, max-age=31536000, immutable");
        PutObjectRequest request;
        try (InputStream input = file.getInputStream()) {
            request = new PutObjectRequest(properties.getBucket().trim(), key, input, metadata);
            client.putObject(request);
            client.setObjectAcl(properties.getBucket().trim(), key, CannedAccessControlList.PublicRead);
        } catch (Exception e) {
            deleteObject(key);
            log.error("上传头像到 OSS 失败，userId={}", userId, e);
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "头像上传失败，请稍后重试");
        }
        return new StoredAvatar(key, publicBaseUrl + "/" + key);
    }

    public void deleteByUrl(String avatarUrl) {
        if (client == null || !StringUtils.hasText(avatarUrl) || !avatarUrl.startsWith(publicBaseUrl + "/")) {
            return;
        }
        String key = URLDecoder.decode(avatarUrl.substring(publicBaseUrl.length() + 1), StandardCharsets.UTF_8);
        deleteObject(key);
    }

    public void deleteObject(String key) {
        if (client == null || !StringUtils.hasText(key)) {
            return;
        }
        try {
            client.deleteObject(properties.getBucket().trim(), key);
        } catch (Exception e) {
            log.warn("删除 OSS 头像失败，key={}：{}", key, e.getMessage());
        }
    }

    static ImageType detectImage(byte[] header) {
        if (startsWith(header, 0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return new ImageType("jpg", "image/jpeg");
        }
        if (startsWith(header, 0, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})) {
            return new ImageType("png", "image/png");
        }
        if (startsWith(header, 0, "GIF87a".getBytes(StandardCharsets.US_ASCII))
            || startsWith(header, 0, "GIF89a".getBytes(StandardCharsets.US_ASCII))) {
            return new ImageType("gif", "image/gif");
        }
        if (startsWith(header, 0, "RIFF".getBytes(StandardCharsets.US_ASCII))
            && startsWith(header, 8, "WEBP".getBytes(StandardCharsets.US_ASCII))) {
            return new ImageType("webp", "image/webp");
        }
        if (startsWith(header, 0, "BM".getBytes(StandardCharsets.US_ASCII))) {
            return new ImageType("bmp", "image/bmp");
        }
        if (startsWith(header, 4, "ftyp".getBytes(StandardCharsets.US_ASCII))
            && (startsWith(header, 8, "avif".getBytes(StandardCharsets.US_ASCII))
                || startsWith(header, 8, "avis".getBytes(StandardCharsets.US_ASCII)))) {
            return new ImageType("avif", "image/avif");
        }
        return null;
    }

    private static boolean startsWith(byte[] source, int offset, byte[] prefix) {
        if (source == null || source.length < offset + prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (source[offset + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private boolean configured() {
        return StringUtils.hasText(properties.getEndpoint()) && StringUtils.hasText(properties.getBucket())
            && StringUtils.hasText(properties.getAccessKeyId())
            && StringUtils.hasText(properties.getAccessKeySecret());
    }

    private String uploadEndpoint() {
        String value = properties.getEndpoint().trim();
        return value.startsWith("http://") || value.startsWith("https://") ? value : "https://" + value;
    }

    private static String stripTrailingSlash(String value) {
        return value.replaceAll("/+$", "");
    }

    @PreDestroy
    void shutdown() {
        if (client != null) {
            client.shutdown();
        }
    }

    record ImageType(String extension, String contentType) {
    }

    public record StoredAvatar(String objectKey, String url) {
    }
}
