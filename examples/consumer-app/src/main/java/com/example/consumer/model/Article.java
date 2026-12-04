package com.example.consumer.model;

import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Custom consumer domain entity extending {@link CrudTimeProp}.
 *
 * <p>Demonstrates how consumer entities automatically inherit audit timestamps
 * (created_at, updated_at, deleted_at), implement {@code BaseEntity}, and resolve
 * their primary key reflectively without boilerplate.</p>
 */
@Entity
@Table(name = "consumer_articles")
@Data
@EqualsAndHashCode(callSuper = true)
public class Article extends CrudTimeProp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "author")
    private String author;
}
