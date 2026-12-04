package org.hashtagcms.core.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "platforms")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Platform extends CrudTimeProp implements Serializable {

    @Id
    private long id;

    @Column(name = "link_rewrite")
    private String linkRewrite;

    private String name;

}
