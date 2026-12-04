package org.hashtagcms.core.dto;


import org.hashtagcms.core.config.JoinType;
import lombok.Data;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@Data
public class RshipMeta {
    private String relationshipType;
    private JoinType joinType;
    private String alias;
    private Class fieldType;
}

