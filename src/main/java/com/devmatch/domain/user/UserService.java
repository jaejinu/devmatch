package com.devmatch.domain.user;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.user.dto.UserProfileResponse;
import com.devmatch.domain.user.dto.UserProfileUpdateRequest;
import com.devmatch.domain.user.dto.UserSummaryResponse;
import com.devmatch.domain.user.dto.UserTechStackResponse;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final UserTechStackService userTechStackService;

    public User findById(Long userId) {
        if (userId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        return userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "user not found: " + userId));
    }

    public UserProfileResponse getProfile(Long userId) {
        User u = findById(userId);
        List<UserTechStackResponse> stacks = userTechStackService.findByUserId(userId);
        return toProfile(u, true, stacks);
    }

    public UserProfileResponse getPublicProfile(Long userId) {
        User u = findById(userId);
        List<UserTechStackResponse> stacks = userTechStackService.findByUserId(userId);
        return toProfile(u, false, stacks);
    }

    @Transactional
    public UserProfileResponse updateProfile(Long userId, UserProfileUpdateRequest req) {
        if (req == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "profile payload required");
        }
        User u = findById(userId);

        if (req.nickname() != null && !req.nickname().isBlank()
            && !req.nickname().equals(u.getNickname())
            && userRepository.existsByNickname(req.nickname())) {
            throw new ApiException(ErrorCode.CONFLICT, "nickname already in use");
        }
        Set<Role> roles = req.preferredRoles() == null
            ? u.getPreferredRoles()
            : new HashSet<>(req.preferredRoles());

        u.updateProfile(
            req.nickname(),
            req.bio(),
            req.portfolio(),
            req.experienceLevel(),
            roles
        );

        List<UserTechStackResponse> stacks = userTechStackService.findByUserId(userId);
        return toProfile(u, true, stacks);
    }

    /**
     * P1 의 GitHub noreply fallback email 을 실제 primary email 로 교체.
     * 동일한 email 이 이미 다른 user 에 매핑되어 있으면 skip (정상적으로는 발생 불가).
     */
    @Transactional
    public void updateEmail(Long userId, String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        User u = findById(userId);
        if (email.equals(u.getEmail())) {
            return;
        }
        userRepository.findByEmail(email).ifPresentOrElse(
            existing -> {
                if (!existing.getId().equals(u.getId())) {
                    log.warn("updateEmail skipped; email already bound to another userId={}",
                        existing.getId());
                }
            },
            () -> u.updateEmail(email)
        );
    }

    public UserSummaryResponse getSummary(Long userId) {
        return UserSummaryResponse.of(findById(userId));
    }

    public List<UserSummaryResponse> getSummaries(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return userRepository.findAllById(ids).stream()
            .map(UserSummaryResponse::of)
            .toList();
    }

    private UserProfileResponse toProfile(User u, boolean includePrivate,
                                          List<UserTechStackResponse> stacks) {
        return new UserProfileResponse(
            u.getId(),
            u.getNickname(),
            includePrivate ? u.getEmail() : null,
            u.getAvatarUrl(),
            u.getGithubUsername(),
            u.getBio(),
            u.getPortfolio(),
            u.getExperienceLevel(),
            u.getPreferredRoles(),
            stacks
        );
    }
}
