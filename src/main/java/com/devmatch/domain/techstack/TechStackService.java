package com.devmatch.domain.techstack;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechStackService {

    private final TechStackRepository techStackRepository;
    private final TechStackQueryRepository techStackQueryRepository;

    @Transactional
    public TechStack create(String name, TechCategory category, String iconUrl) {
        String trimmed = name == null ? null : name.trim();
        if (trimmed == null || trimmed.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "tech stack name is required");
        }
        if (category == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "tech stack category is required");
        }
        if (techStackRepository.existsByName(trimmed)) {
            throw new ApiException(ErrorCode.CONFLICT, "tech stack already exists: " + trimmed);
        }
        TechStack ts = TechStackFactory.create(trimmed, category, iconUrl);
        return techStackRepository.save(ts);
    }

    public Page<TechStack> findAll(Pageable pageable) {
        return techStackRepository.findAll(pageable);
    }

    public TechStack findById(Long id) {
        return techStackRepository.findById(id)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "tech stack not found: " + id));
    }

    public TechStack findByName(String name) {
        return techStackRepository.findByName(name)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "tech stack not found: " + name));
    }

    public List<TechStack> autocomplete(String prefix, int limit) {
        return techStackQueryRepository.autocomplete(prefix, limit <= 0 ? 10 : limit);
    }

    public Page<TechStack> searchByCategory(TechCategory category, String query, Pageable pageable) {
        return techStackQueryRepository.search(category, query, pageable);
    }

    public List<TechStack> findAllByIds(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return techStackRepository.findAllByIdIn(ids);
    }

    public List<TechStack> findAllByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return techStackRepository.findAllByIdIn(ids);
    }

    /**
     * GitHub 언어 자동 태깅 전용 upsert. 존재하지 않으면 {@code defaultCategory} 로 신규 생성.
     * 기본값은 LANGUAGE 이며, 이미 있는 경우 카테고리 변경 없이 기존 엔티티를 반환한다.
     */
    @Transactional
    public TechStack upsertByName(String name, TechCategory defaultCategory) {
        if (name == null || name.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "tech stack name is required");
        }
        String trimmed = name.trim();
        return techStackRepository.findByNameIgnoreCase(trimmed)
            .orElseGet(() -> techStackRepository.save(
                TechStackFactory.create(trimmed,
                    defaultCategory == null ? TechCategory.LANGUAGE : defaultCategory,
                    null)));
    }
}
