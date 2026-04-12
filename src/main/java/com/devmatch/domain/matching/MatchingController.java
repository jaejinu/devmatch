package com.devmatch.domain.matching;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CurrentUser;
import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.matching.dto.MatchRecommendationResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/recommendations")
@RequiredArgsConstructor
public class MatchingController {

    private final MatchingService matchingService;

    @GetMapping
    public ApiResponse<List<MatchRecommendationResponse>> top(
        @CurrentUser AuthPrincipal me,
        @RequestParam(defaultValue = "20") int limit
    ) {
        requireAuth(me);
        return ApiResponse.ok(matchingService.top(me.userId(), limit));
    }

    /**
     * On-demand recompute for the caller. Rate limiting is TODO — will be
     * layered in via the common web filter once P7 adds token buckets.
     */
    @PostMapping("/recompute")
    public ApiResponse<List<MatchRecommendationResponse>> recompute(
        @CurrentUser AuthPrincipal me,
        @RequestParam(defaultValue = "20") int limit
    ) {
        requireAuth(me);
        matchingService.recomputeForUser(me.userId());
        return ApiResponse.ok(matchingService.top(me.userId(), limit));
    }

    private void requireAuth(AuthPrincipal me) {
        if (me == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}
