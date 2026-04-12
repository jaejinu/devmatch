package com.devmatch.domain.search;

import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.devmatch.domain.search.dto.TechStackAutocompleteResponse;
import com.devmatch.domain.techstack.TechStackRepository;
import com.devmatch.domain.user.TechStack;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Elasticsearch-backed autocomplete for tech stacks. Coexists with the
 * Querydsl/DB based autocomplete exposed by {@code TechStackController} (P2).
 */
@Slf4j
@Service
@ConditionalOnBean(ElasticsearchOperations.class)
@RequiredArgsConstructor
public class TechStackAutocompleteService {

    private static final int MAX_LIMIT = 50;

    private final ElasticsearchOperations elasticsearchOperations;
    private final TechStackSearchRepository techStackSearchRepository;
    private final TechStackRepository techStackRepository;

    public List<TechStackAutocompleteResponse> autocomplete(String prefix, int limit) {
        int cap = limit <= 0 ? 10 : Math.min(limit, MAX_LIMIT);
        String safe = prefix == null ? "" : prefix.trim();
        if (safe.isEmpty()) {
            return List.of();
        }

        Query query = Query.of(q -> q.match(m -> m
            .field("name")
            .query(safe)
        ));

        NativeQuery nq = NativeQuery.builder()
            .withQuery(query)
            .withPageable(PageRequest.of(0, cap))
            .build();

        SearchHits<TechStackDocument> hits = elasticsearchOperations.search(nq, TechStackDocument.class);
        return hits.getSearchHits().stream()
            .map(h -> TechStackAutocompleteResponse.of(h.getContent()))
            .toList();
    }

    /** Full-reindex of the {@code tech_stacks} index. Useful after seed migrations. */
    @Transactional(readOnly = true)
    public int bulkReindex() {
        List<TechStack> all = techStackRepository.findAll();
        if (all.isEmpty()) {
            return 0;
        }
        List<TechStackDocument> docs = all.stream().map(TechStackDocument::from).toList();
        techStackSearchRepository.saveAll(docs);
        return docs.size();
    }

    public void index(Long techStackId) {
        if (techStackId == null) {
            return;
        }
        techStackRepository.findById(techStackId)
            .ifPresent(ts -> techStackSearchRepository.save(TechStackDocument.from(ts)));
    }

    public void delete(Long techStackId) {
        if (techStackId == null) {
            return;
        }
        try {
            techStackSearchRepository.deleteById(techStackId);
        } catch (Exception e) {
            log.debug("ES delete tech_stack id={} failed: {}", techStackId, e.getMessage());
        }
    }
}
