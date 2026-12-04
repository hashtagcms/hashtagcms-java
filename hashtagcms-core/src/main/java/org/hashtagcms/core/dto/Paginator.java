package org.hashtagcms.core.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;


@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
public class Paginator implements Serializable {

    @JsonProperty("current_page")
    private long currentPage;

    @JsonProperty("data")
    private List<Map<String, Object>> data;

    @JsonProperty("first_page_url")
    private String firstPageUrl;

    @JsonProperty("from")
    private long from;

    @JsonProperty("last_page")
    private long lastPage;

    @JsonProperty("last_page_url")
    private String lastPageUrl;

    @JsonProperty("links")
    private List<PageLink> links;

    @JsonProperty("next_page_url")
    private String nextPageUrl;

    @JsonProperty("path")
    private String path;

    @JsonProperty("per_page")
    private long perPage;

    @JsonProperty("prev_page_url")
    private String prevPageUrl;

    @JsonProperty("to")
    private long to;

    @JsonProperty("total")
    private long total;
}

