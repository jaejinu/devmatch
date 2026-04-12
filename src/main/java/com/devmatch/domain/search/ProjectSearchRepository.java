package com.devmatch.domain.search;

import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

public interface ProjectSearchRepository
    extends ElasticsearchRepository<ProjectDocument, Long> {
}
