package com.hsinogyu;

import java.io.File;

public class ImageInfo {

    private final File originalFile;
    private final String realExt;
    private final long lastModifiedTime;
    private File tempFile;

    public ImageInfo(File originalFile, String realExt, long lastModifiedTime) {
        this.originalFile = originalFile;
        this.realExt = realExt;
        this.lastModifiedTime = lastModifiedTime;
    }

    public File getOriginalFile() {
        return originalFile;
    }

    public String getRealExt() {
        return realExt;
    }

    public long getLastModifiedTime() {
        return lastModifiedTime;
    }

    public File getTempFile() {
        return tempFile;
    }

    public void setTempFile(File tempFile) {
        this.tempFile = tempFile;
    }
}
