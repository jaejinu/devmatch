package com.devmatch.domain.search;

import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.search.dto.TechStackAutocompleteResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ES-backed tech stack autocomplete. Coexists with P2's DB-based
 * {@code /api/tech-stacks/autocomplete} — this endpoint lives under
 * {@code /api/tech-stacks/search/autocomplete} to avoid URL collisions.
 */
@RestController
@RequestMapping("/api/tech-stacks/search")
@ConditionalOnBean(ElasticsearchOperations.class)
@RequiredArgsConstructor
public class TechStackSearchController {

    private final TechStackAutocompleteService techStackAutocompleteService;

    @GetMapping("/autocomplete")
    public ApiResponse<List<TechStackAutocompleteResponse>> autocomplete(
        @RequestParam String prefix,
        @RequestParam(defaultValue = "10") int limit
    ) {
        return ApiResponse.ok(techStackAutocompleteService.autocomplete(prefix, limit));
    }
}
