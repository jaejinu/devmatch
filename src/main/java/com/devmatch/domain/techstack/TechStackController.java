package com.devmatch.domain.techstack;

import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tech-stacks")
@RequiredArgsConstructor
public class TechStackController {

    private final TechStackService techStackService;

    @GetMapping
    public ApiResponse<Page<TechStackDto.Response>> list(
        @RequestParam(required = false) TechCategory category,
        @RequestParam(name = "q", required = false) String query,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<TechStack> result = techStackService.searchByCategory(category, query, pageable);
        return ApiResponse.ok(result.map(TechStackDto.Response::of));
    }

    @GetMapping("/autocomplete")
    public ApiResponse<List<TechStackAutocompleteDto>> autocomplete(
        @RequestParam String prefix,
        @RequestParam(defaultValue = "10") int limit
    ) {
        List<TechStackAutocompleteDto> out = techStackService.autocomplete(prefix, limit)
            .stream()
            .map(TechStackAutocompleteDto::of)
            .toList();
        return ApiResponse.ok(out);
    }

    @GetMapping("/{id}")
    public ApiResponse<TechStackDto.Response> get(@PathVariable Long id) {
        return ApiResponse.ok(TechStackDto.Response.of(techStackService.findById(id)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TechStackDto.Response> create(@Valid @RequestBody TechStackDto.CreateRequest req) {
        TechStack created = techStackService.create(req.name(), req.category(), req.iconUrl());
        return ApiResponse.ok(TechStackDto.Response.of(created));
    }
}
