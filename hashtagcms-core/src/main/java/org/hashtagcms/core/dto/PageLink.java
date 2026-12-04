package org.hashtagcms.core.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PageLink {

    private String url;
    private String label;
    @Builder.Default
    private boolean active = false;
}
