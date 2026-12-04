package hashtag.cms.core.repo.jparepos;

import hashtag.cms.core.model.Currency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CurrencyRepository extends JpaRepository<Currency, Long> {

    List<Currency> findAll();

    @Query(value = "select c.* from currencies c inner join currency_site cs on cs.currency_id = c.id where cs.site_id = :siteId",
            nativeQuery = true)
    List<Currency> findAllBySiteId(final Long siteId);

}
