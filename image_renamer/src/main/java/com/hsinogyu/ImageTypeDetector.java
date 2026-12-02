package com.hsinogyu;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/* 파일 헤더(매직 바이트)로 실제 이미지 형식 판별 */
public class ImageTypeDetector {

    private static final int HEADER_SIZE = 12;

    private ImageTypeDetector() {
        // 인스턴스 생성 방지
    }

    /* 이미지면 확장자(".jpg" 등) 반환, 아니면 null 반환 */
    public static String detectExtension(File file) {
        byte[] header;

        try (FileInputStream fis = new FileInputStream(file)) {
            header = fis.readNBytes(HEADER_SIZE);
        } catch (IOException e) {
            return null;
        }

        if (header.length < HEADER_SIZE) {
            return null; // 헤더 길이 부족
        }

        if (matches(header, 0, 0xFF, 0xD8, 0xFF)) return ".jpg";
        if (matches(header, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) return ".png";
        if (matches(header, 0, 0x47, 0x49, 0x46, 0x38)                                  // "GIF8"
                && (header[4] == '7' || header[4] == '9') && header[5] == 'a') return ".gif"; // GIF87a / GIF89a
        if (matches(header, 0, 0x42, 0x4D)                                              // "BM"
                && matches(header, 6, 0x00, 0x00, 0x00, 0x00)) return ".bmp";             // 6~9번 예약 영역은 0
        if (matches(header, 0, 0x52, 0x49, 0x46, 0x46)                                  // "RIFF"
                && matches(header, 8, 0x57, 0x45, 0x42, 0x50)) return ".webp";            // "WEBP"
        if (matches(header, 4, 0x66, 0x74, 0x79, 0x70)) {                               // "ftyp"
            String brand = new String(header, 8, 4, StandardCharsets.US_ASCII);
            if (brand.equals("heic") || brand.equals("heix")) return ".heic";            // 아이폰 사진 등
            if (brand.equals("avif") || brand.equals("avis")) return ".avif";
            // mp4·mov 같은 동영상, mif1 같은 범용 브랜드는 건너뜀
        }

        return null;
    }

    /* offset부터 expected 바이트와 일치하는지 검사 */
    private static boolean matches(byte[] header, int offset, int... expected) {
        for (int i = 0; i < expected.length; i++) {
            if ((header[offset + i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }
}
