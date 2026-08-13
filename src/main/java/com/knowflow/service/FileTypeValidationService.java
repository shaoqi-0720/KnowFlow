package com.knowflow.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;





@Service
public class FileTypeValidationService {

    private static final Logger logger = LoggerFactory.getLogger(FileTypeValidationService.class);

    


    private static final Set<String> SUPPORTED_DOCUMENT_EXTENSIONS = new HashSet<>(Arrays.asList(
            
            "pdf",          
            "doc", "docx",  
            "xls", "xlsx",  
            "ppt", "pptx",  
            "txt",          
            "rtf",          
            "md",           
            
            
            "odt",          
            "ods",          
            "odp",          
            
            
            "html", "htm",  
            "xml",          
            "json",         
            "csv",          
            
            
            "epub",         
            
            
            "pages",        
            "numbers",      
            "keynote"       
    ));

    


    private static final Set<String> UNSUPPORTED_EXTENSIONS = new HashSet<>(Arrays.asList(
            
            "jpg", "jpeg", "png", "gif", "bmp", "svg", "webp", "tiff", "ico", "psd",
            
            
            "mp3", "wav", "flac", "aac", "ogg", "wma", "m4a",
            
            
            "mp4", "avi", "mov", "wmv", "flv", "mkv", "webm", "m4v", "3gp",
            
            
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz",
            
            
            "exe", "msi", "dmg", "pkg", "deb", "rpm",
            
            
            "ttf", "otf", "woff", "woff2", "eot",
            
            
            "dwg", "dxf", "step", "iges",
            
            
            "db", "sqlite", "mdb", "accdb",
            
            
            "bin", "dat", "iso", "img"
    ));

    





    public FileTypeValidationResult validateFileType(String fileName) {
        logger.debug("开始验证文件类型: fileName={}", fileName);
        
        if (fileName == null || fileName.trim().isEmpty()) {
            logger.warn("文件名为空或null");
            return new FileTypeValidationResult(false, "文件名不能为空", "unknown", null);
        }

        
        String extension = extractFileExtension(fileName);
        if (extension == null) {
            logger.warn("无法提取文件扩展名: fileName={}", fileName);
            return new FileTypeValidationResult(false, "文件必须有扩展名", "unknown", null);
        }

        String fileType = getFileTypeDescription(extension);
        logger.debug("文件类型识别结果: fileName={}, extension={}, fileType={}", fileName, extension, fileType);

        
        if (SUPPORTED_DOCUMENT_EXTENSIONS.contains(extension)) {
            logger.info("文件类型验证通过: fileName={}, extension={}, fileType={}", fileName, extension, fileType);
            return new FileTypeValidationResult(true, "支持的文件类型", fileType, extension);
        }

        
        if (UNSUPPORTED_EXTENSIONS.contains(extension)) {
            String message = String.format("不支持的文件类型：%s。系统仅支持文档类型文件的解析和向量化", fileType);
            logger.warn("文件类型验证失败: fileName={}, extension={}, fileType={}, reason=unsupported_type", 
                      fileName, extension, fileType);
            return new FileTypeValidationResult(false, message, fileType, extension);
        }

        
        String message = String.format("未知的文件类型：%s。建议使用支持的文档格式（如PDF、Word、Excel、PowerPoint、文本文件等）", fileType);
        logger.warn("文件类型验证失败: fileName={}, extension={}, fileType={}, reason=unknown_type", 
                  fileName, extension, fileType);
        return new FileTypeValidationResult(false, message, fileType, extension);
    }

    





    private String extractFileExtension(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return null;
        }

        int lastDotIndex = fileName.lastIndexOf('.');
        if (lastDotIndex == -1 || lastDotIndex == fileName.length() - 1) {
            return null;
        }

        return fileName.substring(lastDotIndex + 1).toLowerCase();
    }

    





    private String getFileTypeDescription(String extension) {
        if (extension == null) {
            return "unknown";
        }

        
        switch (extension.toLowerCase()) {
            case "pdf":
                return "PDF文档";
            case "doc":
            case "docx":
                return "Word文档";
            case "xls":
            case "xlsx":
                return "Excel表格";
            case "ppt":
            case "pptx":
                return "PowerPoint演示文稿";
            case "txt":
                return "文本文件";
            case "rtf":
                return "富文本文档";
            case "md":
                return "Markdown文档";
            case "odt":
                return "OpenDocument文本";
            case "ods":
                return "OpenDocument表格";
            case "odp":
                return "OpenDocument演示文稿";
            case "html":
            case "htm":
                return "HTML文档";
            case "xml":
                return "XML文档";
            case "json":
                return "JSON文件";
            case "csv":
                return "CSV文件";
            case "epub":
                return "EPUB电子书";
            case "pages":
                return "Apple Pages文档";
            case "numbers":
                return "Apple Numbers表格";
            case "keynote":
                return "Apple Keynote演示文稿";
            case "jpg":
            case "jpeg":
                return "JPEG图片";
            case "png":
                return "PNG图片";
            case "gif":
                return "GIF图片";
            case "bmp":
                return "BMP图片";
            case "svg":
                return "SVG图片";
            case "mp4":
                return "MP4视频";
            case "avi":
                return "AVI视频";
            case "mov":
                return "MOV视频";
            case "mp3":
                return "MP3音频";
            case "wav":
                return "WAV音频";
            case "zip":
                return "ZIP压缩包";
            case "rar":
                return "RAR压缩包";
            case "7z":
                return "7Z压缩包";
            default:
                return extension.toUpperCase() + "文件";
        }
    }

    




    public Set<String> getSupportedFileTypes() {
        Set<String> supportedTypes = new HashSet<>();
        for (String extension : SUPPORTED_DOCUMENT_EXTENSIONS) {
            supportedTypes.add(getFileTypeDescription(extension));
        }
        return supportedTypes;
    }

    




    public Set<String> getSupportedExtensions() {
        return new HashSet<>(SUPPORTED_DOCUMENT_EXTENSIONS);
    }

    


    public static class FileTypeValidationResult {
        private final boolean valid;
        private final String message;
        private final String fileType;
        private final String extension;

        public FileTypeValidationResult(boolean valid, String message, String fileType, String extension) {
            this.valid = valid;
            this.message = message;
            this.fileType = fileType;
            this.extension = extension;
        }

        public boolean isValid() {
            return valid;
        }

        public String getMessage() {
            return message;
        }

        public String getFileType() {
            return fileType;
        }

        public String getExtension() {
            return extension;
        }

        @Override
        public String toString() {
            return String.format("FileTypeValidationResult{valid=%s, message='%s', fileType='%s', extension='%s'}", 
                               valid, message, fileType, extension);
        }
    }
} 