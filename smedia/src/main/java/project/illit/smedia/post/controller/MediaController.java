package project.illit.smedia.post.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.post.dto.MediaUploadResponse;
import project.illit.smedia.post.service.MediaStorageService;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final MediaStorageService mediaStorageService;

    public MediaController(MediaStorageService mediaStorageService) {
        this.mediaStorageService = mediaStorageService;
    }

    @RateLimit(limit = 15, windowSeconds = 60)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<MediaUploadResponse>> uploadMedia(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "posts") String folder
    ) {
        String normalizedFolder = folder != null ? folder.trim().toLowerCase() : "posts";
        boolean isAdmin = hasRole(principal, "ROLE_ADMIN");
        boolean isArtist = hasRole(principal, "ROLE_ARTIST");
        if ("banners".equals(normalizedFolder) && !isAdmin) {
            throw new ForbiddenException("Only administrators can upload community banners");
        }
        if (("shop".equals(normalizedFolder) || "products".equals(normalizedFolder)) && !isAdmin) {
            throw new ForbiddenException("Only administrators can upload shop product media");
        }
        if ("livestreams".equals(normalizedFolder) && !isAdmin && !isArtist) {
            throw new ForbiddenException("Only official artists or administrators can upload livestream media");
        }
        MediaUploadResponse uploaded = mediaStorageService.upload(file, folder, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Media uploaded successfully", uploaded));
    }

    private boolean hasRole(CustomUserDetails user, String authority) {
        if (user == null || user.getAuthorities() == null) {
            return false;
        }
        for (GrantedAuthority ga : user.getAuthorities()) {
            if (authority.equalsIgnoreCase(ga.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
