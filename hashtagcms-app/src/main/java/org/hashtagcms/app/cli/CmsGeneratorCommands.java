package org.hashtagcms.app.cli;

import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Code-generator CLI commands, the Java counterparts of PHP's {@code cms:controller}, {@code cms:model},
 * {@code cms:validator} and {@code cms:auth}. Like PHP, the first three read the table's columns from the live
 * database (see {@link TableScaffold}): the controller gets its listing columns, relations, dropdowns, save code,
 * rules and an {@code addedit.html} form; the model gets an entity and a wrapper with {@code belongsTo} relations
 * and a lang relation; the validator gets PHP's rules. Files go under an output directory (default
 * {@code ./generated}); move them into your source tree. Existing files are not overwritten unless {@code --force}.
 */
@Component
public class CmsGeneratorCommands {

    private final DataSource dataSource;

    public CmsGeneratorCommands(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * The table a generator works from: {@code --table} when given, else the name as a table, else its plural
     * ({@code Product} gives {@code products}). Null when none exists.
     */
    TableScaffold scaffold(String name, String table) {
        java.util.List<String> candidates = new java.util.ArrayList<>();
        if (table != null && !table.isBlank()) {
            candidates.add(table.trim());
        } else {
            String snake = CmsModuleCommands.toSnake(name.trim());
            candidates.add(snake);
            candidates.add(CmsModuleCommands.pluralize(snake));
        }
        for (String candidate : candidates) {
            if (!TableSchema.isSafe(candidate)) continue;
            TableScaffold scaffold = new TableScaffold(candidate, t -> TableSchema.read(dataSource, t), CmsGeneratorCommands::classExists);
            if (scaffold.exists()) return scaffold;
        }
        return null;
    }

    static boolean classExists(String fqcn) {
        try {
            Class.forName(fqcn, false, CmsGeneratorCommands.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private String noTable(String name, String table) {
        String tried = table != null && !table.isBlank() ? table
                : CmsModuleCommands.toSnake(name) + " or " + CmsModuleCommands.pluralize(CmsModuleCommands.toSnake(name));
        return "No table " + tried + " in the database. Create the table first (or pass --table), "
                + "or use ./htcms cms:module to make the table and the module together.";
    }

    @Command(name = "cms:controller", description = "[#CMS]: Create a controller for admin panel (reads the table)", group = "HashtagCMS")
    public String controller(
            @Argument(index = 0, description = "Entity/controller base name, e.g. Product") String name,
            @Option(longName = "table", description = "Table to read (default: the name's plural, e.g. products)") String table,
            @Option(longName = "module", description = "URL segment (defaults to lower-cased name)") String module,
            @Option(longName = "package", description = "Java package", defaultValue = "org.hashtagcms.app.controller") String pkg,
            @Option(longName = "model-package", description = "Package of the entity when the CMS has none", defaultValue = "org.hashtagcms.app.model") String entityPkg,
            @Option(longName = "wrapper-package", description = "Package of the wrapper when the CMS has none", defaultValue = "org.hashtagcms.app.cmsmodel") String wrapperPkg,
            @Option(longName = "output", description = "Output directory", defaultValue = "generated") String output,
            @Option(longName = "force", description = "Overwrite if exists", defaultValue = "false") boolean force) {
        if (name == null || name.isBlank()) {
            return "Usage: ./htcms cms:controller <Name> [--table <table>]";
        }
        TableScaffold scaffold = scaffold(name, table);
        if (scaffold == null) return noTable(name, table);
        String seg = (module == null || module.isBlank()) ? scaffold.cls.toLowerCase() : module.trim();
        String java = write(output, pkg, scaffold.cls + "Controller.java",
                scaffold.controllerSource(pkg, entityPkg, wrapperPkg, seg), force);
        String view = writeFile(Path.of(output, "templates", "views", "be", "modern", seg, "addedit.html"),
                scaffold.templateSource(seg, wrapperPkg), force);
        return "Read " + scaffold.columns.size() + " column(s) of " + scaffold.table
                + (scaffold.hasLang() ? " and " + scaffold.langColumns.size() + " of " + scaffold.langTable : "") + ".\n"
                + java + "\n" + view;
    }

    @Command(name = "cms:model", description = "[#CMS]: Create Admin Model (entity + EloquentWrapper, read from the table)", group = "HashtagCMS")
    public String model(
            @Argument(index = 0, description = "Entity/model base name, e.g. Product") String name,
            @Option(longName = "table", description = "Table to read (default: the name's plural, e.g. products)") String table,
            @Option(longName = "package", description = "Java package of the wrapper", defaultValue = "org.hashtagcms.app.cmsmodel") String pkg,
            @Option(longName = "model-package", description = "Java package of the entity", defaultValue = "org.hashtagcms.app.model") String entityPkg,
            @Option(longName = "output", description = "Output directory", defaultValue = "generated") String output,
            @Option(longName = "force", description = "Overwrite if exists", defaultValue = "false") boolean force) {
        if (name == null || name.isBlank()) {
            return "Usage: ./htcms cms:model <Name> [--table <table>]";
        }
        TableScaffold scaffold = scaffold(name, table);
        if (scaffold == null) return noTable(name, table);
        if (scaffold.columns.stream().filter(TableSchema.Column::primaryKey).count() != 1) {
            return scaffold.table + " has no single-column primary key; cms:model makes models for tables with one (e.g. id).";
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("Read " + scaffold.columns.size() + " column(s) of " + scaffold.table
                + (scaffold.hasLang() ? " and " + scaffold.langColumns.size() + " of " + scaffold.langTable : "") + ".");
        String entity = scaffold.entityFqcn(entityPkg);
        if (entity.startsWith(TableScaffold.CMS_ENTITY_PKG + ".")) {
            out.add("Entity: using the CMS's own " + entity + ".");
        } else {
            out.add(write(output, entityPkg, scaffold.cls + ".java", scaffold.entitySource(entityPkg), force));
            if (scaffold.hasLang()) {
                out.add(write(output, entityPkg, scaffold.cls + "Lang.java", scaffold.langEntitySource(entityPkg), force));
            }
        }
        out.add(write(output, pkg, scaffold.cls + "Wrapper.java", scaffold.wrapperSource(pkg, entityPkg), force));
        if (scaffold.hasLang() && !entity.startsWith(TableScaffold.CMS_ENTITY_PKG + ".")) {
            out.add(write(output, pkg, scaffold.cls + "LangWrapper.java", scaffold.langWrapperSource(pkg, entityPkg), force));
        }
        return String.join("\n", out);
    }

    @Command(name = "cms:validator", description = "[#CMS]: Create a validator rules class from a table's columns", group = "HashtagCMS")
    public String validator(
            @Argument(index = 0, description = "Module/validator base name, e.g. Product") String name,
            @Option(longName = "table", description = "Table to read (default: the name's plural, e.g. products)") String table,
            @Option(longName = "package", description = "Java package", defaultValue = "org.hashtagcms.app.validation") String pkg,
            @Option(longName = "output", description = "Output directory", defaultValue = "generated") String output,
            @Option(longName = "force", description = "Overwrite if exists", defaultValue = "false") boolean force) {
        if (name == null || name.isBlank()) {
            return "Usage: ./htcms cms:validator <Name> [--table <table>]";
        }
        TableScaffold scaffold = scaffold(name, table);
        if (scaffold == null) return noTable(name, table);
        return write(output, pkg, scaffold.cls + "Validator.java", scaffold.validatorSource(pkg), force);
    }

    @Command(name = "cms:auth", description = "[#CMS]: Create auth controller for frontend", group = "HashtagCMS")
    public String auth(
            @Option(longName = "package", description = "Java package", defaultValue = "org.hashtagcms.app.controller") String pkg,
            @Option(longName = "output", description = "Output directory", defaultValue = "generated") String output,
            @Option(longName = "force", description = "Overwrite if exists", defaultValue = "false") boolean force) {
        String body = """
                package %s;

                import org.hashtagcms.core.config.UserType;
                import org.hashtagcms.core.model.User;
                import org.hashtagcms.core.repo.jparepos.UserRepository;
                import jakarta.servlet.http.HttpServletRequest;
                import jakarta.servlet.http.HttpServletResponse;
                import lombok.RequiredArgsConstructor;
                import org.springframework.security.authentication.AuthenticationManager;
                import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
                import org.springframework.security.core.Authentication;
                import org.springframework.security.core.context.SecurityContext;
                import org.springframework.security.core.context.SecurityContextHolder;
                import org.springframework.security.crypto.password.PasswordEncoder;
                import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
                import org.springframework.security.web.context.SecurityContextRepository;
                import org.springframework.stereotype.Controller;
                import org.springframework.web.bind.annotation.PostMapping;
                import org.springframework.web.bind.annotation.RequestParam;

                /**
                 * Frontend auth controller generated by `cms:auth` (PHP counterpart:
                 * cms:auth's Login/Register controllers). Login/logout are handled by
                 * Spring Security's form-login filter (see WebSecurityConfig); this
                 * controller handles registration + auto-login. Customize freely.
                 */
                @Controller
                @RequiredArgsConstructor
                public class AuthController {

                    private final AuthenticationManager authenticationManager;
                    private final UserRepository userRepository;
                    private final PasswordEncoder passwordEncoder;
                    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

                    @PostMapping("/register")
                    public String register(@RequestParam String name,
                                           @RequestParam String email,
                                           @RequestParam String password,
                                           @RequestParam(name = "password_confirmation", required = false) String passwordConfirmation,
                                           @RequestParam(required = false) String redirect,
                                           HttpServletRequest request,
                                           HttpServletResponse response) {
                        String target = (redirect != null && redirect.startsWith("/")) ? redirect : "/";
                        if (isAuthenticated()) {
                            return "redirect:" + target;
                        }
                        if (passwordConfirmation != null && !password.equals(passwordConfirmation)) {
                            return "redirect:/register?error=1";
                        }
                        if (userRepository.getUserByEmail(email).isPresent()) {
                            return "redirect:/register?error=2";
                        }
                        User user = User.builder()
                                .name(name).email(email)
                                .password(passwordEncoder.encode(password))
                                .userType(UserType.Visitor)
                                .build();
                        userRepository.save(user);

                        // Auto-login the new user (form-login-equivalent session).
                        Authentication auth = authenticationManager.authenticate(
                                new UsernamePasswordAuthenticationToken(email, password));
                        SecurityContext context = SecurityContextHolder.createEmptyContext();
                        context.setAuthentication(auth);
                        SecurityContextHolder.setContext(context);
                        securityContextRepository.saveContext(context, request, response);
                        return "redirect:" + target;
                    }

                    private boolean isAuthenticated() {
                        Authentication a = SecurityContextHolder.getContext().getAuthentication();
                        return a != null && a.isAuthenticated()
                                && !(a instanceof org.springframework.security.authentication.AnonymousAuthenticationToken);
                    }
                }
                """.formatted(pkg);
        return write(output, pkg, "AuthController.java", body, force);
    }

    // ── helpers ────────────────────────────────────────────────────────────────
    private static String write(String outputDir, String pkg, String fileName, String content, boolean force) {
        return writeFile(Path.of(outputDir, pkg.replace('.', '/')).resolve(fileName), content, force);
    }

    private static String writeFile(Path file, String content, boolean force) {
        try {
            Files.createDirectories(file.getParent());
            if (Files.exists(file) && !force) {
                return "Refusing to overwrite existing file (use --force): " + file.toAbsolutePath();
            }
            Files.writeString(file, content);
            return "Created: " + file.toAbsolutePath();
        } catch (IOException e) {
            return "Failed to write file: " + e.getMessage();
        }
    }
}
