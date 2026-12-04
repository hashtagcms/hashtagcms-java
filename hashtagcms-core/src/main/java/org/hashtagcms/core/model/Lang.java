package org.hashtagcms.core.model;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.List;

@EqualsAndHashCode(callSuper = true)
@Entity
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
