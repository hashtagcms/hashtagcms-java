package org.hashtagcms.support.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.security.core.userdetails.UserDetailsService;

/** The library's own user store is picked first, so an app's UserDetailsService next to it changes nothing. */
class CmsUserDetailsServiceTest {

    static class LibraryUsers implements CmsUserDetailsService {
        @Override
        public org.springframework.security.core.userdetails.UserDetails loadUserByUsername(String username) {
            return null;
        }
    }

    static class AppUsers implements UserDetailsService {
        @Override
        public org.springframework.security.core.userdetails.UserDetails loadUserByUsername(String username) {
            return null;
        }
    }

    private static UserDetailsService pick(DefaultListableBeanFactory beans) {
        return CmsUserDetailsService.pick(beans.getBeanProvider(UserDetailsService.class));
    }

    private static void add(DefaultListableBeanFactory beans, String name, Class<?> type, boolean primary) {
        RootBeanDefinition definition = new RootBeanDefinition(type);
        definition.setPrimary(primary);
        beans.registerBeanDefinition(name, definition);
    }

    @Test
    void noneGivesNull() {
        assertThat(pick(new DefaultListableBeanFactory())).isNull();
        assertThat(CmsUserDetailsService.pick(null)).isNull();
    }

    @Test
    void theLibraryStoreAlone() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        add(beans, "libraryUsers", LibraryUsers.class, false);
        assertThat(pick(beans)).isInstanceOf(LibraryUsers.class);
    }

    @Test
    void anAppStoreAloneIsUsedAsBefore() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        add(beans, "appUsers", AppUsers.class, false);
        assertThat(pick(beans)).isInstanceOf(AppUsers.class);
    }

    @Test
    void theLibraryStoreWinsOverAnAppStore() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        add(beans, "appUsers", AppUsers.class, false);
        add(beans, "libraryUsers", LibraryUsers.class, false);
        assertThat(pick(beans)).isInstanceOf(LibraryUsers.class);
    }

    @Test
    void theLibraryStoreWinsOverAPrimaryAppStore() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        add(beans, "appUsers", AppUsers.class, true);
        add(beans, "libraryUsers", LibraryUsers.class, false);
        assertThat(pick(beans)).isInstanceOf(LibraryUsers.class);
    }

    @Test
    void twoAppStoresWithoutAPrimaryGiveNullAndDoNotThrow() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        add(beans, "a", AppUsers.class, false);
        add(beans, "b", AppUsers.class, false);
        assertThat(pick(beans)).isNull();
    }

    @Test
    void ofTwoAppStoresThePrimaryOne() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        add(beans, "a", AppUsers.class, false);
        add(beans, "b", AppUsers.class, true);
        assertThat(pick(beans)).isSameAs(beans.getBean("b"));
    }
}
