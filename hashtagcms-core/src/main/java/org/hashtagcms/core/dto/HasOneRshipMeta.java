package org.hashtagcms.core.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@EqualsAndHashCode(callSuper = true)
@Data
@SuperBuilder
@ToString(callSuper = true)
public class HasOneRshipMeta extends RshipMeta {
    private SimpleRshipMeta relatedRship;
    private String idField;
    private String idValue;
}
