package com.devmatch.domain.search;

import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectStatus;
import com.devmatch.domain.search.dto.ProjectSearchRequest;
import com.devmatch.domain.search.dto.ProjectSearchResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ES-backed full-text search for projects.
 * Intentionally split from {@link com.devmatch.domain.project.ProjectController} —
 * this controller owns the {@code /api/projects/search} subpath so the exact-match
 * rule in Spring MVC prevents clashes with {@code GET /api/projects/{id}}.
 */
@RestController
@RequestMapping("/api/projects/search")
@ConditionalOnBean(ElasticsearchOperations.class)
@RequiredArgsConstructor
public class ProjectSearchController {

    private final ProjectSearchService projectSearchService;

    @GetMapping
    public ApiResponse<Page<ProjectSearchResponse>> search(
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(required = false) ProjectStatus status,
        @RequestParam(required = false) ProjectCategory category,
        @RequestParam(name = "stacks", required = false) List<Long> stacks,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        ProjectSearchRequest req = ProjectSearchRequest.of(q, status, category, stacks);
        return ApiResponse.ok(projectSearchService.search(req, pageable));
    }
}
