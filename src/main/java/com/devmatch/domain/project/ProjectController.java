package com.devmatch.domain.project;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CurrentUser;
import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.project.dto.ProjectCreateRequest;
import com.devmatch.domain.project.dto.ProjectDetailResponse;
import com.devmatch.domain.project.dto.ProjectResponse;
import com.devmatch.domain.project.dto.ProjectUpdateRequest;
import jakarta.validation.Valid;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ProjectDetailResponse> create(
        @CurrentUser AuthPrincipal me,
        @Valid @RequestBody ProjectCreateRequest req
    ) {
        requireAuth(me);
        return ApiResponse.ok(projectService.create(me.userId(), req));
    }

    @GetMapping
    public ApiResponse<Page<ProjectResponse>> list(
        @RequestParam(required = false) ProjectStatus status,
        @RequestParam(required = false) ProjectCategory category,
        @RequestParam(name = "techIds", required = false) List<Long> techIds,
        @RequestParam(name = "q", required = false) String query,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Set<Long> ids = techIds == null ? null : new HashSet<>(techIds);
        return ApiResponse.ok(projectService.findList(pageable, status, category, ids, query));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProjectDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.ok(projectService.findDetail(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<ProjectDetailResponse> update(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long id,
        @RequestBody ProjectUpdateRequest req
    ) {
        requireAuth(me);
        return ApiResponse.ok(projectService.update(me.userId(), id, req));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ApiResponse<Void> delete(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long id
    ) {
        requireAuth(me);
        projectService.delete(me.userId(), id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/close-recruiting")
    public ApiResponse<ProjectDetailResponse> closeRecruiting(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long id
    ) {
        requireAuth(me);
        return ApiResponse.ok(projectService.closeRecruiting(me.userId(), id));
    }

    @PostMapping("/{id}/start")
    public ApiResponse<ProjectDetailResponse> start(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long id
    ) {
        requireAuth(me);
        return ApiResponse.ok(projectService.start(me.userId(), id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<ProjectDetailResponse> complete(
        @CurrentUser AuthPrincipal me,
        @PathVariable Long id
    ) {
        requireAuth(me);
        return ApiResponse.ok(projectService.complete(me.userId(), id));
    }

    private void requireAuth(AuthPrincipal me) {
        if (me == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}
