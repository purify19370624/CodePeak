package com.codeleap.problem.job;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 任务原始文件优先放私有 OSS；未配置 OSS 时落数据库，便于本地和自动化测试运行。 */
@Service
public class ProblemJobObjectStore {

    private static final Logger log = LoggerFactory.getLogger(ProblemJobObjectStore.class);

    private final AliyunOssProperties properties;
    private final JdbcTemplate jdbc;
    private OSS client;

    public ProblemJobObjectStore(AliyunOssProperties properties, JdbcTemplate jdbc) {
        this.properties = properties;
        this.jdbc = jdbc;
    }

    @PostConstruct
    void initialize() {
        if (!configured()) return;
        String endpoint = properties.getEndpoint().trim();
        if (!endpoint.startsWith("http://") && !endpoint.startsWith("https://")) {
            endpoint = "https://" + endpoint;
        }
        client = new OSSClientBuilder().build(endpoint,
            properties.getAccessKeyId().trim(), properties.getAccessKeySecret().trim());
    }

    public void put(String key, byte[] content, String contentType) {
        try {
            if (client == null) {
                jdbc.update("INSERT INTO problem_async_payload (object_key, content, content_type) "
                    + "VALUES (?, ?, ?)", key, content, contentType);
                return;
            }
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(content.length);
            metadata.setContentType(contentType);
            String bucket = properties.getBucket().trim();
            client.putObject(new PutObjectRequest(bucket, key, new java.io.ByteArrayInputStream(content), metadata));
            client.setObjectAcl(bucket, key, CannedAccessControlList.Private);
        } catch (Exception e) {
            log.error("保存题目任务对象失败，key={}", key, e);
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "任务文件暂存失败，请稍后重试");
        }
    }

    public byte[] get(String key) {
        try {
            if (client == null) {
                List<byte[]> rows = jdbc.query("SELECT content FROM problem_async_payload WHERE object_key = ?",
                    (rs, rowNum) -> rs.getBytes("content"), key);
                if (rows.isEmpty()) throw new java.util.NoSuchElementException("任务文件不存在");
                return rows.get(0);
            }
            try (InputStream input = client.getObject(properties.getBucket().trim(), key).getObjectContent()) {
                return input.readAllBytes();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BizException biz) throw biz;
            throw new IllegalStateException("读取任务文件失败: " + e.getMessage(), e);
        }
    }

    public void delete(String key) {
        if (!StringUtils.hasText(key)) {
            return;
        }
        try {
            if (client == null) {
                jdbc.update("DELETE FROM problem_async_payload WHERE object_key = ?", key);
                return;
            }
            client.deleteObject(properties.getBucket().trim(), key);
        } catch (RuntimeException e) {
            log.warn("删除题目任务对象失败，key={}：{}", key, e.getMessage());
        }
    }

    private boolean configured() {
        return StringUtils.hasText(properties.getEndpoint()) && StringUtils.hasText(properties.getBucket())
            && StringUtils.hasText(properties.getAccessKeyId())
            && StringUtils.hasText(properties.getAccessKeySecret());
    }

    @PreDestroy
    void shutdown() {
        if (client != null) client.shutdown();
    }
}
