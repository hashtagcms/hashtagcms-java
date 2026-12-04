package org.hashtagcms.core.dto;

import lombok.*;
import lombok.experimental.SuperBuilder;

@EqualsAndHashCode(callSuper = true)
@Data
@SuperBuilder
@ToString(callSuper = true)
public class SimpleRshipMeta extends RshipMeta {
    private String joinCol;
    private String referenceCol;
    private String otherTable;
}