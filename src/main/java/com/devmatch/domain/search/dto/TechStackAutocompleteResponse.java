package com.devmatch.domain.search.dto;

import com.devmatch.domain.search.TechStackDocument;
import com.devmatch.domain.user.TechCategory;

public record TechStackAutocompleteResponse(
    Long id,
    String name,
    TechCategory category
) {

    public static TechStackAutocompleteResponse of(TechStackDocument doc) {
        return new TechStackAutocompleteResponse(doc.getId(), doc.getName(), doc.getCategory());
    }
}
