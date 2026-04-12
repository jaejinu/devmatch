package com.devmatch.domain.user;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CurrentUser;
import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.user.dto.UserProfileResponse;
import com.devmatch.domain.user.dto.UserProfileUpdateRequest;
import com.devmatch.infra.github.model.ActivitySnapshot;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserProfileEnricher userProfileEnricher;

    @GetMapping("/api/me/profile")
    public ApiResponse<UserProfileResponse> myProfile(@CurrentUser AuthPrincipal me) {
        requireAuth(me);
        return ApiResponse.ok(userService.getProfile(me.userId()));
    }

    @PutMapping("/api/me/profile")
    public ApiResponse<UserProfileResponse> updateMyProfile(
        @CurrentUser AuthPrincipal me,
        @Valid @RequestBody UserProfileUpdateRequest request
    ) {
        requireAuth(me);
        return ApiResponse.ok(userService.updateProfile(me.userId(), request));
    }

    @GetMapping("/api/users/{id}/profile")
    public ApiResponse<UserProfileResponse> publicProfile(@PathVariable("id") Long id) {
        return ApiResponse.ok(userService.getPublicProfile(id));
    }

    @PostMapping("/api/me/sync-github")
    public ApiResponse<ActivitySnapshot> syncGithub(@CurrentUser AuthPrincipal me) {
        requireAuth(me);
        User user = userService.findById(me.userId());
        ActivitySnapshot snap = userProfileEnricher.enrichFromGithub(user);
        return ApiResponse.ok(snap);
    }

    private void requireAuth(AuthPrincipal me) {
        if (me == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}
