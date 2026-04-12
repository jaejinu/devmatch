package com.devmatch.domain.user;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.JwtProperties;
import com.devmatch.common.security.JwtService;
import com.devmatch.domain.user.dto.TokenResponse;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public TokenResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "refresh token missing");
        }
        Long userId = jwtService.parseRefresh(refreshToken)
            .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "invalid refresh token"));

        String newRefresh = jwtService.rotateRefresh(refreshToken);
        if (newRefresh == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "refresh token not recognized");
        }

        String nickname = userRepository.findById(userId)
            .map(User::getNickname)
            .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "user no longer exists"));

        String newAccess = jwtService.issueAccessToken(userId, nickname);
        Instant accessExp = Instant.now().plus(jwtProperties.accessTokenTtl());
        return new TokenResponse(newAccess, newRefresh, accessExp);
    }

    public void logout(Long userId) {
        jwtService.revokeAllRefresh(userId);
    }
}
