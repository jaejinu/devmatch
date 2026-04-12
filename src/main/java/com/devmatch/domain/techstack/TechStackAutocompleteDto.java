package com.devmatch.domain.techstack;

import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;

/**
 * Autocomplete 결과용 경량 DTO.
 * Frontend 가 pill/chip UI 에서 name 만 쓰는 경우가 많지만 category 도 함께 제공한다.
 */
public record TechStackAutocompleteDto(Long id, String name, TechCategory category) {

    public static TechStackAutocompleteDto of(TechStack ts) {
        return new TechStackAutocompleteDto(ts.getId(), ts.getName(), ts.getCategory());
    }
}
