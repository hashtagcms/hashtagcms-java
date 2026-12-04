package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LangData implements Serializable {

    /** Unique identifier for the language */
    private long id;

    /** Display name of the language (e.g., "English", "Français") */
    private String name;

    /** ISO 639-1 language code (e.g., "en", "fr", "es") */
    private String isoCode;

    /** Full language code including country/region (e.g., "en-US", "fr-FR") */
    private String languageCode;

    /** Short date format for this language, e.g. {@code MM/dd/yyyy}. */
    private String dateFormatLite;

    /** Full date format for this language. */
    private String dateFormatFull;

    /** Flag (0/1): the language is written right to left. */
    private Byte isRtl;
}
