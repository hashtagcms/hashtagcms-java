package com.example.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hashtagcms.core.security.CustomUserDetailsService;
import org.hashtagcms.support.security.CmsUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.web.servlet.MockMvc;

/**
 * An app with a sign-in of its own declares a {@link UserDetailsService} next to the library's. The whole app (the
 * website's and the admin panel's security chains, remember-me, "log out other devices") must still start, and the
 * library must keep reading its own users.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class AppOwnUserDetailsServiceIntegrationTest {

    @TestConfiguration
    static class AppSignIn {
        @Bean
        UserDetailsService appUsers() {
            return username -> {
                throw new UsernameNotFoundException(username);
            };
        }
    }

    @Autowired
    private ObjectProvider<UserDetailsService> userDetailsServices;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void theAppStartsAndTheLibraryKeepsItsOwnUsers() throws Exception {
        assertThat(userDetailsServices.stream().count()).isEqualTo(2);
        assertThat(CmsUserDetailsService.pick(userDetailsServices)).isInstanceOf(CustomUserDetailsService.class);
        mockMvc.perform(get("/admin/login")).andExpect(status().isOk());
    }
}
