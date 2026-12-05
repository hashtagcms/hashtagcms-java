package org.hashtagcms.support.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PostgresUrlDefaultsTest {

    @Test
    void addsUntypedStringsToPostgresUrlsOnly() {
        assertEquals("jdbc:postgresql://db:5432/htcms?stringtype=unspecified",
                HashtagCmsDefaultsEnvironmentPostProcessor.withUntypedStrings("jdbc:postgresql://db:5432/htcms"));
        assertEquals("jdbc:postgresql://db/htcms?ssl=true&stringtype=unspecified",
                HashtagCmsDefaultsEnvironmentPostProcessor.withUntypedStrings("jdbc:postgresql://db/htcms?ssl=true"));
        assertEquals("jdbc:postgresql://db/htcms?stringtype=varchar",
                HashtagCmsDefaultsEnvironmentPostProcessor.withUntypedStrings("jdbc:postgresql://db/htcms?stringtype=varchar"));
        assertEquals("jdbc:mysql://db/htcms",
                HashtagCmsDefaultsEnvironmentPostProcessor.withUntypedStrings("jdbc:mysql://db/htcms"));
    }
}
