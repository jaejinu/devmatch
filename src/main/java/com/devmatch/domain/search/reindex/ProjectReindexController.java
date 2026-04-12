package com.devmatch.domain.search.reindex;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CurrentUser;
import com.devmatch.common.web.ApiResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal admin-ish API to force full re-indexing. Authentication is required
 * (role-based ADMIN separation is deferred to P9/P10).
 */
@RestController
@RequestMapping("/internal/search/reindex")
@ConditionalOnBean(ElasticsearchOperations.class)
@RequiredArgsConstructor
public class ProjectReindexController {

    private final SearchReindexService searchReindexService;

    @PostMapping("/projects")
    public ApiResponse<Map<String, Object>> reindexProjects(@CurrentUser AuthPrincipal me) {
        requireAuth(me);
        int count = searchReindexService.reindexAllProjects();
        return ApiResponse.ok(Map.of("indexed", count));
    }

    @PostMapping("/tech-stacks")
    public ApiResponse<Map<String, Object>> reindexTechStacks(@CurrentUser AuthPrincipal me) {
        requireAuth(me);
        int count = searchReindexService.reindexAllTechStacks();
        return ApiResponse.ok(Map.of("indexed", count));
    }

    private void requireAuth(AuthPrincipal me) {
        if (me == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}
