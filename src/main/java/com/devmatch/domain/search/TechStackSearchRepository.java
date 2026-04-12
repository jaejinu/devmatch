package com.devmatch.domain.search;

import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

public interface TechStackSearchRepository
    extends ElasticsearchRepository<TechStackDocument, Long> {
}
