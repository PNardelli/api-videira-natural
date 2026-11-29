package com.api.uteis;

import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

public class Base64MultipartFile implements MultipartFile {

    private final byte[] content;
    private final String name;
    private final String originalFilename;
    private final String contentType;

    public Base64MultipartFile(byte[] content, String name, String originalFilename, String contentType) {
        this.content = content != null ? content : new byte[0];
        this.name = name;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
    }

    public static Base64MultipartFile fromDataUri(String dataUri, String fieldName) {
        String contentType = "image/jpeg";
        String base64Part = dataUri;

        if (dataUri.contains(",")) {
            String[] parts = dataUri.split(",", 2);
            String header = parts[0]; // ex: "data:image/png;base64"
            base64Part = parts[1];

            if (header.startsWith("data:") && header.contains(";")) {
                contentType = header.substring(5, header.indexOf(";"));
            }
        }

        base64Part = base64Part.replaceAll("\\s+", "");

        String extension = contentType.contains("/")
                ? contentType.substring(contentType.indexOf("/") + 1)
                : "jpg";
        String filename = fieldName + "." + extension;

        byte[] bytes = Base64.getDecoder().decode(base64Part);
        return new Base64MultipartFile(bytes, fieldName, filename, contentType);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getOriginalFilename() {
        return originalFilename;
    }

    @Override
    public String getContentType() {
        return contentType;
    }

    @Override
    public boolean isEmpty() {
        return content.length == 0;
    }

    @Override
    public long getSize() {
        return content.length;
    }

    @Override
    public byte[] getBytes() {
        return content;
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(content);
    }

    @Override
    public void transferTo(File dest) throws IOException {
        Files.write(dest.toPath(), content);
    }

    @Override
    public void transferTo(Path dest) throws IOException {
        Files.write(dest, content);
    }
}