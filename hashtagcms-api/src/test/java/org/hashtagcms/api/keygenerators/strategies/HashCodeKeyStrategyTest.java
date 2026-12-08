package org.hashtagcms.api.keygenerators.strategies;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the JPA repository cache key against cross-repository collisions: many
 * repositories declare the same cached method name and argument shape (e.g.
 * {@code findAllBySiteIdCached(long)}), so the key MUST include the declaring class,
 * or one type's cached rows are served for another.
 */
class HashCodeKeyStrategyTest {

    interface ZoneRepoStub { java.util.List<?> findAllBySiteIdCached(long siteId); java.util.List<?> findAll(); }
    interface PlatformRepoStub { java.util.List<?> findAllBySiteIdCached(long siteId); java.util.List<?> findAll(); }
    interface SiteRepoStub { Object findByContextCached(String context); Object findByContextAndLangCached(String context, long langId); }

    private final DefaultHashCodeKeyStrategy strategy = new DefaultHashCodeKeyStrategy();

    private String key(Class<?> iface, String method, Class<?>[] sig, Object... args) throws Exception {
        Method m = iface.getMethod(method, sig);
        return strategy.generateKey("dev", null, m, args);
    }

    @Test
    void sameMethodOnDifferentReposDoesNotCollide() throws Exception {
        String zone = key(ZoneRepoStub.class, "findAllBySiteIdCached", new Class[]{long.class}, 1L);
        String platform = key(PlatformRepoStub.class, "findAllBySiteIdCached", new Class[]{long.class}, 1L);

        assertThat(zone).isNotEqualTo(platform);
        assertThat(zone).startsWith("ZoneRepoStub.findAllBySiteIdCached_");
        assertThat(platform).startsWith("PlatformRepoStub.findAllBySiteIdCached_");
    }

    @Test
    void noArgMethodsAreDisambiguatedByClassAndMethod() throws Exception {
        String zone = key(ZoneRepoStub.class, "findAll", new Class[]{});
        String platform = key(PlatformRepoStub.class, "findAll", new Class[]{});

        assertThat(zone).isNotEqualTo(platform);
        assertThat(zone).isEqualTo("ZoneRepoStub.findAll");
        assertThat(platform).isEqualTo("PlatformRepoStub.findAll");
    }

    @Test
    void differentArgsProduceDifferentKeys() throws Exception {
        String s1 = key(ZoneRepoStub.class, "findAllBySiteIdCached", new Class[]{long.class}, 1L);
        String s2 = key(ZoneRepoStub.class, "findAllBySiteIdCached", new Class[]{long.class}, 2L);
        assertThat(s1).isNotEqualTo(s2);
    }

    @Test
    void argumentsWithTheSameHashCodeDoNotCollide() throws Exception {
        // "Aa" and "BB" have the same String.hashCode(): a hashed key served one site's row for the other.
        String a = key(SiteRepoStub.class, "findByContextCached", new Class[]{String.class}, "Aa");
        String b = key(SiteRepoStub.class, "findByContextCached", new Class[]{String.class}, "BB");
        assertThat(a).isNotEqualTo(b);
        // nor can two argument lists run together into the same text
        String c = key(SiteRepoStub.class, "findByContextAndLangCached", new Class[]{String.class, long.class}, "a|1", 2L);
        String d = key(SiteRepoStub.class, "findByContextAndLangCached", new Class[]{String.class, long.class}, "a", 12L);
        assertThat(c).isNotEqualTo(d);
    }
}
