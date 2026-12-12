package org.hashtagcms.core.model;


import org.hibernate.annotations.SQLRestriction;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.List;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "langs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Lang extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String isoCode;
    private String languageCode;
    private String dateFormatLite;
    private String dateFormatFull;
    private Byte isRtl;

    @OneToMany(mappedBy = "lang")
    @JsonManagedReference("siteLang-lang")
    private List<SiteLang> langs;



    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}
