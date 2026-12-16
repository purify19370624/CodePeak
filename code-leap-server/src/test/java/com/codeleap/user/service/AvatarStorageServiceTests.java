package com.codeleap.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class AvatarStorageServiceTests {

    @Test
    void recognizesSupportedImageSignatures() {
        assertEquals("image/jpeg", detect(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0}).contentType());
        assertEquals("image/png", detect(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}).contentType());
        assertEquals("image/gif", detect("GIF89a".getBytes(StandardCharsets.US_ASCII)).contentType());
        assertEquals("image/webp", detect(withPrefix("RIFF0000WEBP", 16)).contentType());
        assertEquals("image/bmp", detect("BM".getBytes(StandardCharsets.US_ASCII)).contentType());
        assertEquals("image/avif", detect(withPrefix("0000ftypavif", 16)).contentType());
    }

    @Test
    void rejectsActiveContentAndUnknownFiles() {
        assertNull(detect("<svg xmlns='http://www.w3.org/2000/svg'>".getBytes(StandardCharsets.UTF_8)));
        assertNull(detect("<html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)));
        assertNull(detect(new byte[0]));
    }

    private static AvatarStorageService.ImageType detect(byte[] header) {
        return AvatarStorageService.detectImage(header);
    }

    private static byte[] withPrefix(String value, int length) {
        byte[] bytes = new byte[length];
        byte[] prefix = value.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(prefix, 0, bytes, 0, prefix.length);
        return bytes;
    }
}
