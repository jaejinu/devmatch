package com.devmatch.domain.user;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.techstack.TechStackService;
import com.devmatch.domain.user.dto.UserTechStackRequest;
import com.devmatch.domain.user.dto.UserTechStackResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserTechStackService {

    /** 언어 자동 태깅 시 가져올 최대 언어 개수. */
    private static final int AUTO_TAG_LIMIT = 10;

    private final UserTechStackRepository userTechStackRepository;
    private final TechStackService techStackService;

    public List<UserTechStackResponse> findByUserId(Long userId) {
        return userTechStackRepository.findAllByUserId(userId)
            .stream()
            .map(UserTechStackResponse::of)
            .toList();
    }

    /**
     * 유저 프로필 수정 UI 의 "내 기술 스택" 일괄 교체. 기존 매핑 전부 삭제 후 신규 일괄 저장.
     */
    @Transactional
    public List<UserTechStackResponse> replace(User user, List<UserTechStackRequest> requests) {
        if (user == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        userTechStackRepository.deleteAllByUser(user);
        if (requests == null || requests.isEmpty()) {
            return List.of();
        }

        Set<Long> ids = new HashSet<>();
        for (UserTechStackRequest r : requests) {
            ids.add(r.techStackId());
        }
        List<TechStack> stacks = techStackService.findAllByIds(ids);
        if (stacks.size() != ids.size()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "one or more techStackId not found");
        }
        Map<Long, TechStack> byId = new HashMap<>(stacks.size());
        for (TechStack ts : stacks) {
            byId.put(ts.getId(), ts);
        }
        List<UserTechStack> toSave = new ArrayList<>(requests.size());
        for (UserTechStackRequest r : requests) {
            TechStack ts = byId.get(r.techStackId());
            toSave.add(UserTechStackFactory.create(user, ts, r.proficiency()));
        }
        List<UserTechStack> saved = userTechStackRepository.saveAll(toSave);
        return saved.stream().map(UserTechStackResponse::of).toList();
    }

    /**
     * GitHub languages API 결과로부터 상위 {@link #AUTO_TAG_LIMIT} 개 언어를 UserTechStack 에 추가한다.
     * 기존에 이미 해당 TechStack 이 매핑되어 있으면 {@code proficiency} 를 덮어쓰지 않는다.
     * 기본 proficiency 는 {@link Proficiency#INTERMEDIATE}.
     *
     * @return 실제로 새로 추가된 건수
     */
    @Transactional
    public int upsertFromGithubLanguages(User user, Map<String, Long> languageBytes) {
        if (user == null || languageBytes == null || languageBytes.isEmpty()) {
            return 0;
        }
        List<Map.Entry<String, Long>> topN = languageBytes.entrySet().stream()
            .filter(e -> e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null && e.getValue() > 0)
            .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
            .limit(AUTO_TAG_LIMIT)
            .toList();

        int added = 0;
        for (Map.Entry<String, Long> e : topN) {
            TechStack ts = techStackService.upsertByName(e.getKey(), TechCategory.LANGUAGE);
            var existing = userTechStackRepository.findByUserAndTechStack(user, ts);
            if (existing.isPresent()) {
                continue;
            }
            userTechStackRepository.save(
                UserTechStackFactory.create(user, ts, Proficiency.INTERMEDIATE));
            added++;
        }
        if (added > 0) {
            log.info("Auto-tagged {} TechStack entries from GitHub languages for userId={}",
                added, user.getId());
        }
        return added;
    }
}
