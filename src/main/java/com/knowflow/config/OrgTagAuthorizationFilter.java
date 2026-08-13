package com.knowflow.config;

import com.knowflow.model.FileUpload;
import com.knowflow.repository.FileUploadRepository;
import com.knowflow.utils.JwtUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

















@Component
public class OrgTagAuthorizationFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(OrgTagAuthorizationFilter.class);
    private static final String DEFAULT_ORG_TAG = "DEFAULT"; 
    private static final String PRIVATE_TAG_PREFIX = "PRIVATE_"; 

    @Autowired
    private JwtUtils jwtUtils;
    
    @Autowired
    private FileUploadRepository fileUploadRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String path = request.getRequestURI();
            
            
            
            
            if (path.matches(".*/upload/chunk.*") ||
                path.matches(".*/upload/merge.*") ||
                path.matches(".*/upload/status.*") ||
                path.matches(".*/documents/uploads.*") ||
                path.matches(".*/documents/accessible.*") ||
                path.matches(".*/documents/page-preview.*") ||
                path.matches(".*/search/hybrid.*") ||
                (path.matches(".*/documents/[a-fA-F0-9]{32}.*") &&
                        ("DELETE".equals(request.getMethod()) || "POST".equals(request.getMethod())))) {
                
                String operation = "未知操作";
                if (path.contains("/chunk")) {
                    operation = "分片上传";
                } else if (path.contains("/merge")) {
                    operation = "合并分片";
                } else if (path.contains("/status")) {
                    operation = "获取上传状态";
                } else if (path.contains("/uploads")) {
                    operation = "获取用户文档";
                } else if (path.contains("/accessible")) {
                    operation = "获取可访问文档";
                } else if (path.contains("/page-preview")) {
                    operation = "获取 PDF 单页预览";
                } else if (path.contains("/search/hybrid")) {
                    operation = "混合检索";
                } else if ("DELETE".equals(request.getMethod()) && path.matches(".*/documents/[a-fA-F0-9]{32}.*")) {
                    operation = "删除文档";
                } else if ("POST".equals(request.getMethod()) && path.matches(".*/documents/[a-fA-F0-9]{32}/reindex.*")) {
                    operation = "重建文档索引";
                }
                
                logger.info("处理{}请求: {}", operation, path);
                
                
                String token = extractToken(request);
                if (token != null) {
                    String userId = jwtUtils.extractUserIdFromToken(token);
                    String role = jwtUtils.extractRoleFromToken(token);
                    String orgTags = jwtUtils.extractOrgTagsFromToken(token);
                    if (userId != null) {
                        request.setAttribute("userId", userId);
                        request.setAttribute("role", role);
                        request.setAttribute("orgTags", orgTags);
                        logger.debug("为{}请求设置userId属性: {}, role: {}, orgTags: {}", operation, userId, role, orgTags);
                    } else {
                        logger.warn("{}请求中无法从token提取userId", operation);
                    }
                } else {
                    logger.warn("{}请求中未找到有效token", operation);
                }
                
                filterChain.doFilter(request, response);
                return;
            }
            
            boolean isChunkUpload = path.matches(".*/upload/chunk.*");
            logger.debug("请求路径: {}, 是否为分片上传: {}", path, isChunkUpload);
            
            
            String resourceId = extractResourceIdFromPath(request);
            
            
            if (resourceId == null) {
                logger.debug("未找到资源ID，直接放行");
                filterChain.doFilter(request, response);
                return;
            }
            
            
            ResourceInfo resourceInfo = getResourceInfo(resourceId);
            
            
            if (isChunkUpload && resourceInfo == null) {
                logger.debug("分片上传 - 首次上传文件(无记录)，放行请求: {}", resourceId);
                filterChain.doFilter(request, response);
                return;
            }
            
            
            if (resourceInfo == null) {
                logger.debug("资源未找到，返回404: {}", resourceId);
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            
            String resourceOrgTag = resourceInfo.getOrgTag();
            
            
            if (resourceInfo.isPublic() || 
                resourceOrgTag == null || 
                resourceOrgTag.isEmpty() || 
                DEFAULT_ORG_TAG.equals(resourceOrgTag)) {
                logger.debug("资源是公开的或无组织标签或属于默认组织，放行请求");
                filterChain.doFilter(request, response);
                return;
            }
            
            
            String token = extractToken(request);
            if (token == null) {
                logger.debug("未找到Token，返回401");
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            
            
            String username = jwtUtils.extractUsernameFromToken(token);
            String role = jwtUtils.extractRoleFromToken(token);
            
            
            if (username != null && username.equals(resourceInfo.getOwner())) {
                logger.debug("用户是资源拥有者，放行请求");
                filterChain.doFilter(request, response);
                return;
            }
            
            
            if ("ADMIN".equals(role)) {
                logger.debug("用户是管理员，放行请求");
                filterChain.doFilter(request, response);
                return;
            }
            
            
            if (resourceOrgTag.startsWith(PRIVATE_TAG_PREFIX)) {
                
                logger.debug("私人资源，且用户不是拥有者或管理员，拒绝访问");
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            
            
            String userOrgTags = jwtUtils.extractOrgTagsFromToken(token);
            if (userOrgTags == null || userOrgTags.isEmpty()) {
                logger.debug("用户没有组织标签，拒绝访问");
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            
            
            if (isUserAuthorized(userOrgTags, resourceOrgTag)) {
                logger.debug("用户有访问权限，放行请求");
                filterChain.doFilter(request, response);
            } else {
                logger.debug("用户组织标签不匹配资源组织，拒绝访问");
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            }
        } catch (Exception e) {
            logger.error("组织标签授权过滤器发生错误: {}", e.getMessage(), e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }
    
    


    private String extractResourceIdFromPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        logger.debug("提取资源ID，请求路径: {}", path);
        
        
        
        if (path.matches(".*/files/[^/]+.*")) {
            String fileId = path.replaceAll(".*/files/([^/]+).*", "$1");
            logger.debug("检测到文件资源请求，提取ID: {}", fileId);
            return fileId;
        }
        
        
        if (path.matches(".*/documents/[a-fA-F0-9]{32}.*")) {
            String fileMd5 = path.replaceAll(".*/documents/([a-fA-F0-9]{32}).*", "$1");
            logger.debug("检测到文档删除请求，提取文件MD5: {}", fileMd5);
            return fileMd5;
        }
        
        
        if (path.matches(".*/documents/\\d+.*")) {
            String docId = path.replaceAll(".*/documents/(\\d+).*", "$1");
            logger.debug("检测到文档资源请求，提取ID: {}", docId);
            return docId;
        }
        
        
        if (path.matches(".*/upload/chunk.*")) {
            String fileMd5 = request.getHeader("X-File-MD5");
            logger.debug("检测到分片上传请求，从请求头提取文件MD5: {}", fileMd5);
            return fileMd5;
        }
        
        
        if (path.matches(".*/knowledge/[^/]+.*")) {
            String knowledgeId = path.replaceAll(".*/knowledge/([^/]+).*", "$1");
            logger.debug("检测到知识库资源请求，提取ID: {}", knowledgeId);
            return knowledgeId;
        }
        
        logger.debug("未匹配到任何资源类型，返回null");
        return null;
    }
    
    



    private ResourceInfo getResourceInfo(String resourceId) {
        if (resourceId == null) {
            logger.debug("资源ID为空，无法获取资源信息");
            return null;
        }
        
        logger.debug("尝试获取资源信息，资源ID: {}", resourceId);
        
        
        Optional<FileUpload> fileUpload = fileUploadRepository.findFirstByFileMd5OrderByCreatedAtDesc(resourceId);
        if (fileUpload.isPresent()) {
            FileUpload file = fileUpload.get();
            ResourceInfo info = new ResourceInfo(
                file.getUserId(),
                file.getOrgTag(),
                file.isPublic()
            );
            logger.debug("成功找到文件资源信息 => 资源ID: {}, 拥有者: {}, 组织标签: {}, 是否公开: {}", 
                        resourceId, info.getOwner(), info.getOrgTag(), info.isPublic());
            return info;
        } else {
            logger.debug("在文件上传表中未找到资源 => 资源ID: {}", resourceId);
        }
        
        
        
        
        logger.debug("未找到任何资源信息 => 资源ID: {}", resourceId);
        return null;
    }
    
    


    private boolean isPublicResource(String resourceId) {
        ResourceInfo resourceInfo = getResourceInfo(resourceId);
        return resourceInfo != null && resourceInfo.isPublic();
    }
    
    


    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
    
    


    private boolean isUserAuthorized(String userOrgTags, String resourceOrgTag) {
        
        Set<String> userTags = Arrays.stream(userOrgTags.split(","))
                .collect(Collectors.toSet());
        
        
        return userTags.contains(resourceOrgTag);
    }
    
    


    private static class ResourceInfo {
        private final String owner;
        private final String orgTag;
        private final boolean isPublic;
        
        public ResourceInfo(String owner, String orgTag, boolean isPublic) {
            this.owner = owner;
            this.orgTag = orgTag;
            this.isPublic = isPublic;
        }
        
        public String getOwner() {
            return owner;
        }
        
        public String getOrgTag() {
            return orgTag;
        }
        
        public boolean isPublic() {
            return isPublic;
        }
    }
} 
