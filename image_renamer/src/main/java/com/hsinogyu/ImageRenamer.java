package com.hsinogyu;

import java.io.File;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class ImageRenamer {

    /*
     * totalCount   : 이름을 바꿀 이미지 수
     * successCount : 이름 변경에 성공한 수
     * skippedCount : 이미지가 아니라서 건너뛴 파일 수
     * aborted      : 임시 이름 단계에서 실패해 전부 원래대로 되돌렸는지 여부
     * failures     : 실패한 파일과 이유
     */
    public record Result(
            int totalCount,
            int successCount,
            int skippedCount,
            boolean aborted,
            List<String> failures
    ) {

        public Result {
            failures = List.copyOf(failures);
        }

        public int failCount() {
            return totalCount - successCount;
        }
    }

    private record Scan(
            List<ImageInfo> images,
            int skippedCount
    ) {
    }

    public Result rename(File folder, String baseName) {
        // 검증 (파일을 건드리기 전에)
        validateBaseName(folder, baseName);

        // 수집
        Scan scan = collectImages(folder);
        List<ImageInfo> imageInfos = scan.images();

        // 정렬 (수정 시간순, 같으면 원래 이름순)
        imageInfos.sort(Comparator.comparingLong(ImageInfo::getLastModifiedTime)
                .thenComparing(info -> info.getOriginalFile().getName()));

        List<String> failures = new ArrayList<>();

        // 임시 이름 (하나라도 실패하면 전부 되돌리고 중단)
        if (!moveToTempNames(folder, imageInfos, failures)) {
            rollbackTempNames(imageInfos, failures);
            return new Result(imageInfos.size(), 0, scan.skippedCount(), true, failures);
        }

        // 최종 이름
        int successCount = moveToFinalNames(folder, imageInfos, baseName, failures);

        return new Result(imageInfos.size(), successCount, scan.skippedCount(), false, failures);
    }

    /* 최종 이름이 경로로 만들어지는지 확인, 안 되면 예외 */
    private void validateBaseName(File folder, String baseName) {
        try {
            folder.toPath().resolve(baseName + "001.jpg");
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("파일 이름으로 쓸 수 없는 문자가 있습니다: " + baseName, e);
        }
    }

    private Scan collectImages(File folder) {
        List<ImageInfo> list = new ArrayList<>();
        int skippedCount = 0;

        File[] files = folder.listFiles();
        if (files == null) {
            return new Scan(list, 0);
        }

        for (File originalFile : files) {
            if (!originalFile.isFile() || originalFile.isHidden()) {
                continue; // 폴더, 숨김 파일(desktop.ini 등)은 제외
            }

            String realExt = ImageTypeDetector.detectExtension(originalFile);
            if (realExt != null) {
                list.add(new ImageInfo(originalFile, realExt, originalFile.lastModified()));
            } else {
                skippedCount++;
            }
        }

        return new Scan(list, skippedCount);
    }

    /* 기존 파일명과 충돌하지 않도록 임시 이름(UUID)으로 먼저 변경, 하나라도 실패하면 false 반환 */
    private boolean moveToTempNames(File folder, List<ImageInfo> imageInfos, List<String> failures) {
        for (ImageInfo info : imageInfos) {
            File tempFile = new File(folder, UUID.randomUUID() + info.getRealExt());
            try {
                Files.move(info.getOriginalFile().toPath(), tempFile.toPath());
                info.setTempFile(tempFile);
            } catch (IOException e) {
                failures.add(info.getOriginalFile().getName() + " - " + reasonOf(e));
                return false;
            }
        }
        return true;
    }

    /* 임시 이름으로 옮긴 파일을 모두 원래 이름으로 되돌림 */
    private void rollbackTempNames(List<ImageInfo> imageInfos, List<String> failures) {
        for (ImageInfo info : imageInfos) {
            if (info.getTempFile() != null && !restoreOriginalName(info)) {
                failures.add(info.getOriginalFile().getName()
                        + " - 되돌리지 못해 " + info.getTempFile().getName() + " 이름으로 남음");
            }
        }
    }

    /* 정렬 순서대로 "이름+번호" 부여, 성공 개수 반환 */
    private int moveToFinalNames(File folder, List<ImageInfo> imageInfos, String baseName, List<String> failures) {
        int digits = Math.max(3, String.valueOf(imageInfos.size()).length()); // 최소 3자리, 파일이 많으면 확장
        int number = 1;
        int successCount = 0;

        for (ImageInfo info : imageInfos) {
            while (true) {
                String finalName = String.format("%s%0" + digits + "d%s", baseName, number, info.getRealExt());
                try {
                    Files.move(info.getTempFile().toPath(), new File(folder, finalName).toPath());
                    number++;
                    successCount++;
                    break;
                } catch (FileAlreadyExistsException e) {
                    number++; // 대상이 아닌 파일이 이미 쓰는 이름이면 다음 번호로
                } catch (IOException e) {
                    String state = restoreOriginalName(info)
                            ? "원래 이름 유지"
                            : info.getTempFile().getName() + " 이름으로 남음";
                    failures.add(info.getOriginalFile().getName() + " - " + reasonOf(e) + " (" + state + ")");
                    break;
                }
            }
        }
        return successCount;
    }

    /* 임시 이름을 원래 이름으로 복구, 성공 여부 반환 */
    private boolean restoreOriginalName(ImageInfo info) {
        try {
            Files.move(info.getTempFile().toPath(), info.getOriginalFile().toPath());
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /* 사용자에게 보여 줄 실패 이유 */
    private static String reasonOf(IOException e) {
        if (e instanceof AccessDeniedException) {
            return "접근이 거부됨 (권한이 없거나 다른 프로그램이 사용 중)";
        }
        if (e instanceof NoSuchFileException) {
            return "파일을 찾을 수 없음";
        }
        if (e instanceof FileSystemException fse && fse.getReason() != null) {
            return fse.getReason(); // 윈도우는 "다른 프로세스가 파일을 사용 중..." 같은 OS 메시지
        }
        return e.getClass().getSimpleName();
    }
}
