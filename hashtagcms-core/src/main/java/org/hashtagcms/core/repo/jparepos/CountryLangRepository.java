package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.CountryLang;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CountryLangRepository extends JpaRepository<CountryLang, CountryLang.CountryLangId> {

    List<CountryLang> findAll();
}
