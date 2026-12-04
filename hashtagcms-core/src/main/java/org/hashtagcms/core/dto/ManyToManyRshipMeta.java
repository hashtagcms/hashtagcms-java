package org.hashtagcms.core.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.List;

@EqualsAndHashCode(callSuper = true)
@SuperBuilder
@Data
@ToString(callSuper = true)
public class ManyToManyRshipMeta extends RshipMeta {
    private String joinTable;
    private List<JoinColumnMeta> joinColumns;
    private List<JoinColumnMeta> inverseJoinColumns;
    private String otherEntity;

}