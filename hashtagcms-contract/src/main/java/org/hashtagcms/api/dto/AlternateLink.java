package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** One hreflang link of a page (load-data {@code meta.alternates}): the language code, or {@code x-default}, and its URL. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AlternateLink implements Serializable {

    /** The language's ISO code, or {@code x-default}. */
    private String lang;

    /** The page's canonical URL in that language. */
    private String href;
}
