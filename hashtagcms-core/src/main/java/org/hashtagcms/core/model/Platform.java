package org.hashtagcms.core.model;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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
    @GeneratedValue(strategy = GenerationType.IDENTITY) // the database assigns the id (MySQL AUTO_INCREMENT, PostgreSQL IDENTITY)
    private long id;

    @Column(name = "link_rewrite")
    private String linkRewrite;

    private String name;

}
