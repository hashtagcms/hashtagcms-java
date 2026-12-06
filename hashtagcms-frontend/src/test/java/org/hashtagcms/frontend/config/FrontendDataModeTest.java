package org.hashtagcms.frontend.config;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.spi.FrontendDataMode;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.apache.http.Header;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.diagnostics.FailureAnalyzedException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The four mode values, the startup checks, and that exactly one provider exists whatever the order. */
class FrontendDataModeTest {

    @Test
    void fourValuesTwoModes() {
        assertThat(FrontendDataMode.of("database")).isEqualTo(FrontendDataMode.DATABASE);
        assertThat(FrontendDataMode.of("local")).isEqualTo(FrontendDataMode.DATABASE);
        assertThat(FrontendDataMode.of(" Database ")).isEqualTo(FrontendDataMode.DATABASE);
        assertThat(FrontendDataMode.of(null)).isEqualTo(FrontendDataMode.DATABASE);
        assertThat(FrontendDataMode.of("")).isEqualTo(FrontendDataMode.DATABASE);
        assertThat(FrontendDataMode.of("api")).isEqualTo(FrontendDataMode.API);
        assertThat(FrontendDataMode.of("remote")).isEqualTo(FrontendDataMode.API);
        assertThat(FrontendDataMode.of("REMOTE")).isEqualTo(FrontendDataMode.API);
        assertThatThrownBy(() -> FrontendDataMode.of("http"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("htcms.frontend.data.mode=http").hasMessageContaining("database, local, api, remote");
    }

    @Test
    void apiModeNeedsAUrlAndWrongValuesStopStartup() {
        FrontendDataProperties p = new FrontendDataProperties();
        p.afterPropertiesSet(); // database by default, no URL needed

        p.setMode("api");
        assertThatThrownBy(p::afterPropertiesSet).isInstanceOf(FailureAnalyzedException.class)
                .hasMessageContaining("api-base-url is not set");
        p.setApiBaseUrl(" https://admin.example.com/hashtag-cms/api/hashtagcms/ ");
        p.afterPropertiesSet();
        assertThat(p.getApiBaseUrl()).isEqualTo("https://admin.example.com/hashtag-cms/api/hashtagcms");
        assertThat(p.dataMode()).isEqualTo(FrontendDataMode.API);

        p.setMode("sideways");
        assertThatThrownBy(p::afterPropertiesSet).isInstanceOf(FailureAnalyzedException.class)
                .hasMessageContaining("not a valid value");
    }

    @Test
    void frontendOnlyJarInDatabaseModeSaysWhatToSet() {
        assertThatThrownBy(() -> new FrontendAutoConfiguration().databaseModeWithoutApiModule())
                .isInstanceOf(FailureAnalyzedException.class)
                .hasMessageContaining("hashtagcms-api module is not on the classpath");
    }

    // The same guards as ApiAutoConfiguration's local provider and FrontendAutoConfiguration's remote one.
    @Configuration
    static class LocalSide {
        @Bean
        @Conditional(FrontendDataMode.Database.class)
        @ConditionalOnMissingBean(LoadDataProvider.class)
        LoadDataProvider local() {
            return new Named("local");
        }
    }

    @Configuration
    static class RemoteSide {
        @Bean
        @Conditional(FrontendDataMode.Api.class)
        @ConditionalOnMissingBean(LoadDataProvider.class)
        LoadDataProvider remote() {
            return new Named("remote");
        }
    }

    record Named(String name) implements LoadDataProvider {
        @Override
        public ContentResponse loadData(LoadDataRequest r, List<Header> h, Map<String, Object> q, boolean c) {
            return null;
        }

        @Override
        public ConfigData getSiteConfig(LoadDataRequest r, boolean c) {
            return null;
        }
    }

    private static String provider(String mode, Class<?> first, Class<?> second) {
        ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(first, second);
        if (mode != null) runner = runner.withPropertyValues("htcms.frontend.data.mode=" + mode);
        String[] out = new String[1];
        runner.run(ctx -> out[0] = ((Named) ctx.getBean(LoadDataProvider.class)).name());
        return out[0];
    }

    @Test
    void aWrongValueStopsStartupBeforeAnyBean() {
        new ApplicationContextRunner().withUserConfiguration(LocalSide.class, RemoteSide.class)
                .withPropertyValues("htcms.frontend.data.mode=sideways")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure()
                        .isInstanceOf(FailureAnalyzedException.class)
                        .hasMessageContaining("not a valid value"));
    }

    @Test
    void exactlyOneProviderInEitherOrder() {
        for (Class<?>[] order : new Class<?>[][]{{LocalSide.class, RemoteSide.class}, {RemoteSide.class, LocalSide.class}}) {
            assertThat(provider(null, order[0], order[1])).isEqualTo("local");
            assertThat(provider("database", order[0], order[1])).isEqualTo("local");
            assertThat(provider("local", order[0], order[1])).isEqualTo("local");
            assertThat(provider("api", order[0], order[1])).isEqualTo("remote");
            assertThat(provider("remote", order[0], order[1])).isEqualTo("remote");
        }
    }
}
