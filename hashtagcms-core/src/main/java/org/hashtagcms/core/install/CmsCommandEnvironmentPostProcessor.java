package org.hashtagcms.core.install;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.ClassUtils;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lets any app built on the HashtagCMS modules run {@code cms:install} from its own jar, without the bundle:
 * {@code java -jar my-app.jar cms:install --admin-email you@example.com --admin-password '...'}.
 *
 * <p>When the command line holds {@code cms:install}, the app starts without its web server and without background
 * work, {@link CmsInstallRunner} runs the install, and the app exits. The bundle has its own console (Spring Shell)
 * for every {@code cms:*} command, so nothing changes there.</p>
 */
public class CmsCommandEnvironmentPostProcessor implements EnvironmentPostProcessor {

    /** Set to the command being run; {@link CmsInstallRunner} runs only when it is {@code cms:install}. */
    public static final String COMMAND_PROPERTY = "htcms.cli.command";
    public static final String INSTALL = "cms:install";

    /** The bundle's console; when it is present, it handles {@code cms:*} itself. */
    static final String SPRING_SHELL = "org.springframework.shell.core.command.annotation.Command";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!isInstallCommand(environment.getProperty("nonOptionArgs"))
                || ClassUtils.isPresent(SPRING_SHELL, getClass().getClassLoader())) {
            return;
        }
        Map<String, Object> cli = new LinkedHashMap<>();
        cli.put(COMMAND_PROPERTY, INSTALL);
        cli.put("spring.main.web-application-type", "none");
        cli.put("htcms.jobs.consume", "false");
        cli.put("htcms.cache.warmup.enabled", "false");
        cli.put("htcms.db.migrate", "false");
        environment.getPropertySources().addFirst(new MapPropertySource("hashtagcmsCliCommand", cli));
    }

    static boolean isInstallCommand(String nonOptionArgs) {
        return nonOptionArgs != null
                && Arrays.stream(nonOptionArgs.split(",")).map(String::trim).anyMatch(INSTALL::equals);
    }
}
