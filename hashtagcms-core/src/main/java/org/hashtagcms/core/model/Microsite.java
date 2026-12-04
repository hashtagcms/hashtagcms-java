package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "microsites")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Microsite extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(nullable = false)
    private String name;

    @Column(name = "link_rewrite", nullable = false)
    private String linkRewrite;

    @Column(name = "home_url", nullable = false)
    private String homeUrl;

    private String logo;
    private String logo2;

    @Column(name = "header_content", columnDefinition = "text")
    private String headerContent;

    @Column(name = "footer_content", columnDefinition = "text")
    private String footerContent;

    @Column(name = "meta_title", columnDefinition = "text")
    private String metaTitle;

    @Column(name = "meta_keywords", columnDefinition = "text")
    private String metaKeywords;

    @Column(name = "meta_description", columnDefinition = "text")
    private String metaDescription;

    @Column(name = "meta_robots", columnDefinition = "text")
    private String metaRobRobots;

    private String channel;

    @Column(name = "login_url")
    private String loginUrl;

    @Builder.Default
    private Integer revalidate = 0;

    @Column(name = "publish_status")
    @Builder.Default
    private Integer publishStatus = 0;

    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return true;
    }
}
