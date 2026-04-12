package com.devmatch.domain.project;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CurrentUser;
import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.project.dto.ApplicationResponse;
import com.devmatch.domain.project.dto.ApplicationSubmitRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProjectApplicationController {

    private final ProjectApplicationService applicationService;

    @PostMapping("/api/projects/{projectId}/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ApplicationResponse> submit(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long projectId,
        @Valid @RequestBody ApplicationSubmitRequest req
    ) {
        requireAuth(me);
        return ApiResponse.ok(applicationService.submit(me.userId(), projectId, req));
    }

    @GetMapping("/api/projects/{projectId}/applications")
    public ApiResponse<Page<ApplicationResponse>> listForProject(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long projectId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        requireAuth(me);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ApiResponse.ok(applicationService.listForProject(me.userId(), projectId, pageable));
    }

    @PostMapping("/api/applications/{applicationId}/accept")
    public ApiResponse<ApplicationResponse> accept(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long applicationId
    ) {
        requireAuth(me);
        return ApiResponse.ok(applicationService.accept(me.userId(), applicationId));
    }

    @PostMapping("/api/applications/{applicationId}/reject")
    public ApiResponse<ApplicationResponse> reject(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long applicationId
    ) {
        requireAuth(me);
        return ApiResponse.ok(applicationService.reject(me.userId(), applicationId));
    }

    @GetMapping("/api/me/applications")
    public ApiResponse<Page<ApplicationResponse>> myApplications(
        @CurrentUser AuthPrincipal me,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        requireAuth(me);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ApiResponse.ok(applicationService.listForApplicant(me.userId(), pageable));
    }

    private void requireAuth(AuthPrincipal me) {
        if (me == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}
