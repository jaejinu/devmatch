package com.devmatch.domain.search;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectRepository;
import com.devmatch.domain.search.dto.ProjectSearchRequest;
import com.devmatch.domain.search.dto.ProjectSearchResponse;
import com.devmatch.domain.techstack.TechStackRepository;
import com.devmatch.domain.user.TechStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.client.elc.NativeQueryBuilder;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.highlight.Highlight;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightField;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightFieldParameters;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@ConditionalOnBean(ElasticsearchOperations.class)
@RequiredArgsConstructor
public class ProjectSearchServiceImpl implements ProjectSearchService {

    private static final String[] PRE_TAGS = {"<em>"};
    private static final String[] POST_TAGS = {"</em>"};

    private final ElasticsearchOperations elasticsearchOperations;
    private final ProjectSearchRepository projectSearchRepository;
    private final ProjectRepository projectRepository;
    private final TechStackRepository techStackRepository;

    @Override
    public Page<ProjectSearchResponse> search(ProjectSearchRequest req, Pageable pageable) {
        BoolQuery.Builder bool = new BoolQuery.Builder();

        if (req != null && req.hasQuery()) {
            bool.must(m -> m.multiMatch(mm -> mm
                .query(req.q())
                .fields("title^3", "description")
            ));
        } else {
            bool.must(m -> m.matchAll(ma -> ma));
        }
        if (req != null && req.status() != null) {
            bool.filter(f -> f.term(t -> t.field("status").value(req.status().name())));
        }
        if (req != null && req.category() != null) {
            bool.filter(f -> f.term(t -> t.field("category").value(req.category().name())));
        }
        if (req != null && req.techStackIds() != null && !req.techStackIds().isEmpty()) {
            List<co.elastic.clients.elasticsearch._types.FieldValue> values = req.techStackIds().stream()
                .map(co.elastic.clients.elasticsearch._types.FieldValue::of)
                .toList();
            bool.filter(f -> f.terms(t -> t
                .field("techStackIds")
                .terms(tt -> tt.value(values))));
        }

        Query query = Query.of(q -> q.bool(bool.build()));

        NativeQueryBuilder builder = NativeQuery.builder()
            .withQuery(query)
            .withPageable(pageable);

        // Highlight only when there is an actual query term — otherwise ES returns nothing to mark up.
        if (req != null && req.hasQuery()) {
            HighlightField titleField = new HighlightField("title",
                HighlightFieldParameters.builder().withNumberOfFragments(0).build());
            HighlightField descField = new HighlightField("description",
                HighlightFieldParameters.builder().withNumberOfFragments(1).withFragmentSize(160).build());
            Highlight highlight = new Highlight(
                HighlightParameters.builder()
                    .withPreTags(PRE_TAGS)
                    .withPostTags(POST_TAGS)
                    .build(),
                List.of(titleField, descField));
            builder.withHighlightQuery(new org.springframework.data.elasticsearch.core.query.HighlightQuery(
                highlight, ProjectDocument.class));
        }

        SearchHits<ProjectDocument> hits = elasticsearchOperations.search(builder.build(), ProjectDocument.class);

        List<ProjectSearchResponse> content = hits.getSearchHits().stream()
            .map(ProjectSearchServiceImpl::toResponse)
            .toList();
        return new PageImpl<>(content, pageable, hits.getTotalHits());
    }

    @Override
    @Transactional(readOnly = true)
    public void index(Long projectId) {
        if (projectId == null) {
            return;
        }
        Project project = projectRepository.findById(projectId).orElse(null);
        if (project == null) {
            // Source of truth says it's gone — mirror the deletion into ES.
            delete(projectId);
            return;
        }
        List<String> names = resolveTechStackNames(project.getTechStackIds());
        projectSearchRepository.save(ProjectDocument.from(project, names));
    }

    @Override
    @Transactional(readOnly = true)
    public int bulkReindex() {
        List<Project> all = projectRepository.findAll();
        if (all.isEmpty()) {
            return 0;
        }
        // Preload names in a single query to avoid N+1
        Set<Long> allStackIds = all.stream()
            .flatMap(p -> p.getTechStackIds() == null ? java.util.stream.Stream.empty() : p.getTechStackIds().stream())
            .collect(Collectors.toSet());
        Map<Long, String> idToName = allStackIds.isEmpty()
            ? Map.of()
            : techStackRepository.findAllByIdIn(allStackIds).stream()
                .collect(Collectors.toMap(TechStack::getId, TechStack::getName));

        List<ProjectDocument> docs = all.stream()
            .map(p -> {
                List<String> names = new ArrayList<>();
                if (p.getTechStackIds() != null) {
                    for (Long id : p.getTechStackIds()) {
                        String n = idToName.get(id);
                        if (n != null) {
                            names.add(n);
                        }
                    }
                }
                return ProjectDocument.from(p, names);
            })
            .toList();
        projectSearchRepository.saveAll(docs);
        return docs.size();
    }

    @Override
    public void delete(Long projectId) {
        if (projectId == null) {
            return;
        }
        try {
            projectSearchRepository.deleteById(projectId);
        } catch (Exception e) {
            log.debug("ES delete failed (may not exist) id={}: {}", projectId, e.getMessage());
        }
    }

    private List<String> resolveTechStackNames(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return techStackRepository.findAllByIdIn(ids).stream()
            .map(TechStack::getName)
            .toList();
    }

    private static ProjectSearchResponse toResponse(SearchHit<ProjectDocument> hit) {
        ProjectDocument doc = hit.getContent();
        String hlTitle = firstHighlight(hit.getHighlightFields().get("title"));
        String hlDesc = firstHighlight(hit.getHighlightFields().get("description"));
        return ProjectSearchResponse.of(doc, hlTitle, hlDesc, (float) hit.getScore());
    }

    private static String firstHighlight(List<String> fragments) {
        if (fragments == null || fragments.isEmpty()) {
            return null;
        }
        return fragments.get(0);
    }
}
