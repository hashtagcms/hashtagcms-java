package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.core.security.CustomUserDetails;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.exceptions.TemplateInputException;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Composes a full HTML page from a {@link ContentResponse}, mirroring the PHP
 * LayoutManager: it takes the theme skeleton, fills each hook placeholder with its
 * modules (each module rendered through its Thymeleaf view {@code views/fe/<theme>/<viewName>}),
 * wraps it with the theme header/footer content, and substitutes the asset placeholders
 * ({@code %{resource_path}%}, {@code %{css_path}%}, {@code %{js_path}%}, {@code %{image_path}%}
 * (alias {@code %{img_path}%}) and {@code %{version}%}); see {@link #replaceAssetPlaceholders}.
 *
 * <p>A theme can own the whole document: when {@code views/fe/<theme>/_layout_/index} exists (the counterpart of the PHP theme's
 * {@code _layout_/index.blade.php}) it is rendered instead of the built-in {@code <html>} wrapper, with the variables listed on
 * {@link #renderLayout}. An application can add variables to every template with a {@link PageModelContributor} bean.
 */
@Slf4j
@Component
public class PageRenderer {

    /**
     * Extras key: a {@code Map<String, ViewOverride>} keyed by a module's view name, to show
     * that module with another view and other data on this request only (PHP
     * {@code replaceViewWith}). The loaded modules may be cached and shared, so they are
     * never changed: the override is applied while rendering.
     */
    public static final String VIEW_OVERRIDES = "viewOverrides";

    /** Another view, and the data it renders, for one module on one request. */
    public record ViewOverride(String viewName, Object data) {}

    private final SpringTemplateEngine templateEngine;
    private final FrontendHelper helper;

    private String contextPath;

    /** Normalised so a root context ({@code /}) never yields {@code //path} links. */
    @Value("${server.servlet.context-path:}")
    void setContextPath(String contextPath) {
        this.contextPath = org.hashtagcms.core.web.ContextPaths.normalize(contextPath);
    }

    /**
     * Where theme assets live under the site root: {@code <base>/<theme directory>} (PHP:
     * {@code assets_path.base_path}). Which theme, and so which template and asset folder,
     * always comes from the themes table: a page uses its category's theme, the 404 page its
     * site's theme. An application that already publishes its assets elsewhere sets the base.
     */
    @Value("${htcms.frontend.theme-assets-base:assets/fe}")
    private String themeAssetsBase = "assets/fe";

    @Value("${htcms.frontend.lang:en}")
    private String defaultLang;

    @Value("${htcms.frontend.platform:web}")
    private String defaultPlatform;

    /** Application beans that add variables to the layout, the error pages and every module template. */
    private List<PageModelContributor> contributors = List.of();

    /** Theme directory -> whether it has a {@code _layout_/index} template (looked up once). */
    private final Map<String, Boolean> layoutPresence = new ConcurrentHashMap<>();

    public PageRenderer(SpringTemplateEngine templateEngine, FrontendHelper helper) {
        this.templateEngine = templateEngine;
        this.helper = helper;
    }

    @Autowired(required = false)
    public void setContributors(List<PageModelContributor> contributors) {
        this.contributors = contributors != null ? contributors : List.of();
    }

    /** Render the complete HTML document for a loaded page. */
    public String render(ContentResponse response) {
        return render(response, java.util.Collections.emptyMap(), false);
    }

    /**
     * Render the page, exposing additional variables (e.g. request-scoped
     * {@code errorMessage}) to every module template.
     */
    public String render(ContentResponse response, Map<String, Object> extras) {
        return render(response, extras, false);
    }

    /**
     * Render the page. When {@code langOrPlatformInUrl} is {@code true} (the request URL
     * carried a language or platform segment), the {@code h.path(...)} link helper keeps the
     * resolved {@code lang/platform} prefix on generated links so navigation stays in the
     * same language/platform — mirroring PHP's {@code htcms_get_path} +
     * {@code LayoutManager::hasLangOrPlatformInUrl()}.
     */
    public String render(ContentResponse response, Map<String, Object> extras, boolean langOrPlatformInUrl) {
        Map<String, Object> ex = extras != null ? extras : java.util.Collections.emptyMap();
        MetaData meta = response != null ? response.getMetaData() : null;
        if (meta == null || meta.getTheme() == null) {
            return "<!doctype html><html><body><h1>No content</h1></body></html>";
        }
        ThemeData theme = meta.getTheme();
        if (resolveThemeDir(theme) == null) {
            log.warn("[frontend] theme '{}' has no directory set: set it in Themes", theme.getName());
            return "<!doctype html><html><body style='font-family:sans-serif;padding:2rem'>"
                    + "<h1>This page's theme has no directory</h1><p>Set the theme's directory in the admin (Themes).</p></body></html>";
        }

        // View + asset folders follow the CATEGORY's theme directory (themes.directory), so
        // categories of one site can render from different themes and asset folders.
        String themeAssetBase = resolveThemeAssets(theme);
        // Per-render helper so h.img()/h.asset() in module templates resolve against
        // the category theme's assets, and h.trans() resolves in the page's language.
        String localeIso = meta.getLang() != null ? meta.getLang().getIsoCode() : null;
        FrontendHelper themedHelper = helper.withThemeAssets(themeAssetBase).withLocale(localeIso);
        // When the URL carried a language/platform segment, keep the resolved lang/platform
        // prefix on links (htcms_get_path). The platform link-rewrite and language ISO come
        // from the resolved page meta.
        if (langOrPlatformInUrl) {
            String platformLr = meta.getPlatform() != null ? meta.getPlatform().getLinkRewrite() : null;
            String prefix = buildUrlPrefix(localeIso, platformLr);
            if (prefix != null) {
                themedHelper = themedHelper.withUrlPrefix(prefix);
            }
        }
        // The page, its config and modules (h.siteProps(), h.configData(), h.sharedData(), h.languageUrl()) and the
        // request host (per-domain CDN asset address).
        Object configExtra = ex.get(CONFIG_DATA);
        themedHelper = themedHelper.withHost(requestHost()).withPage(new PageState(meta,
                configExtra instanceof org.hashtagcms.api.dto.ConfigData cd ? cd : null, pageModules(theme)));
        String assetBase = themedHelper.assetBase();
        String cssPath = assetBase + "/css";
        String jsPath = assetBase + "/js";
        String imgPath = assetBase + "/img";

        // 1) Body: fill hook placeholders in the skeleton with rendered modules.
        String body = theme.getSkeleton() != null ? theme.getSkeleton() : "";
        if (theme.getHooks() != null) {
            for (HookDataWithModule hook : theme.getHooks()) {
                String hookHtml = renderHook(hook, meta, ex, themedHelper);
                if (hook.getPlaceholder() != null) {
                    body = body.replace(hook.getPlaceholder(), hookHtml);
                }
            }
        }

        // Modules placed straight in the skeleton (%{cms.module.<alias>}%), as PHP DataLoader does.
        if (theme.getModules() != null) {
            for (ModuleData m : theme.getModules()) {
                if (m.getAlias() != null) {
                    body = body.replace(modulePlaceholder(m.getAlias()), renderModule(m, meta, ex, themedHelper));
                }
            }
        }
        // PHP getEssentialsElements(): the flash message box goes first in the body.
        body = flashBanner(ex) + body;

        // 2) Head + footer content from the theme.
        String headContent = nullToEmpty(theme.getHeaderContent());
        String footerContent = nullToEmpty(theme.getFooterContent());
        Html html = response.getHtml();
        String title = resolveTitle(meta, html);
        // Festivals showing today (PHP LayoutManager::getBodyCss / getBodyBackgroundImage): the first one's body
        // class goes before the theme's, and its image becomes the page background.
        List<Map<String, Object>> festivals = festivalsOf(ex);
        Map<String, Object> festival = festivals.isEmpty() ? null : festivals.get(0);
        String bodyClass = (festival != null && festival.get("bodyCss") != null ? festival.get("bodyCss") + " " : "")
                + nullToEmpty(theme.getBodyClass());
        bodyClass = bodyClass.trim();
        String festivalImage = festival != null && festival.get("image") != null ? festival.get("image").toString() : "";
        String bodyStyle = festivalImage.isBlank() ? "" : "background-image: url('" + themedHelper.media(festivalImage)
                + "');background-repeat: no-repeat;background-attachment: fixed;background-position: center;";
        // SEO meta tags plus the SEO module's own head/footer HTML (PHP getHtmlMetaData).
        // PHP DataLoader: the site's favicon (through the media path, so it works from a bucket too), else the theme's img/favicon.png.
        String favicon = meta.getSite() != null && meta.getSite().getFavicon() != null && !meta.getSite().getFavicon().isBlank()
                ? themedHelper.media(meta.getSite().getFavicon()) : imgPath + "/favicon.png";
        String seoHead = "<link rel=\"shortcut icon\" href=\"" + escapeAttr(favicon) + "\">\n"
                + seoMeta(html, meta.getCategory()) + joinHtml(html != null && html.getHead() != null ? html.getHead().getHeaderContent() : null);
        String seoFooter = joinHtml(html != null && html.getBody() != null && html.getBody().getBodyFooter() != null
                ? html.getBody().getBodyFooter().getFooterContent() : null);

        Map<String, Object> layoutExtras = new java.util.HashMap<>(ex);
        layoutExtras.putIfAbsent("festivals", festivals);
        layoutExtras.put("bodyStyle", bodyStyle);
        String laidOut = renderLayout(resolveThemeDir(theme), meta, themedHelper, layoutExtras, body, headContent, footerContent, title, bodyClass, assetBase, cssPath, jsPath, imgPath,
                seoHead, seoFooter);
        StringBuilder doc = new StringBuilder(laidOut != null ? laidOut : "");
        if (laidOut == null) {
            doc.ensureCapacity(body.length() + headContent.length() + 512);
            doc.append("<!DOCTYPE html>\n<html lang=\"")
               .append(meta.getLang() != null && meta.getLang().getIsoCode() != null ? meta.getLang().getIsoCode() : "en")
               .append("\">\n<head>\n<meta charset=\"utf-8\">\n")
               .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
               .append("<meta name=\"csrf-token\" content=\"").append(CSRF_PLACEHOLDER).append("\">\n")
               .append("<title>").append(escape(title)).append("</title>\n")
               .append(seoHead)
               .append(headContent).append("\n</head>\n<body class=\"").append(escape(bodyClass)).append("\"")
               .append(bodyStyle.isEmpty() ? "" : " style=\"" + escape(bodyStyle) + "\"").append(">\n")
               .append(body).append("\n").append(footerContent).append(seoFooter).append("\n</body>\n</html>");
        }

        // 3) Substitute asset-path placeholders; clear any unresolved CMS placeholders.
        return replaceAssetPlaceholders(doc.toString(), assetBase, themedHelper.getVersion())
                .replace(CSRF_PLACEHOLDER, escape(currentCsrfToken()))
                .replaceAll("%\\{cms\\.hook\\.[^}]*\\}%", "")
                .replaceAll("%\\{cms\\.module\\.[^}]*\\}%", "")
                .replaceAll("%\\{cms\\.data[^}]*\\}%", "");
    }

    /**
     * Fills the theme asset placeholders (the PHP names): {@code %{resource_path}%} is the theme's
     * asset folder, {@code %{css_path}%}, {@code %{js_path}%} and {@code %{image_path}%} its
     * {@code css}, {@code js} and {@code img} folders ({@code %{img_path}%} is an alias), and
     * {@code %{version}%} the frontend asset version ({@code htcms.frontend.version}). When no version is
     * set, a {@code ?v=%{version}%} (or {@code &v=}, {@code version=}) query is dropped whole, so
     * URLs stay clean.
     */
    static String replaceAssetPlaceholders(String html, String assetBase, String version) {
        String v = version == null ? "" : version.trim();
        if (v.isEmpty()) {
            html = html.replaceAll("[?&](?:v|version)=%\\{version\\}%", "");
        }
        return html
                .replace("%{resource_path}%", assetBase)
                .replace("%{css_path}%", assetBase + "/css")
                .replace("%{js_path}%", assetBase + "/js")
                .replace("%{image_path}%", assetBase + "/img")
                .replace("%{img_path}%", assetBase + "/img")
                .replace("%{version}%", v);
    }

    /**
     * Extras key for a {@code Function<List<String>, List<ModuleData>>} that loads modules by alias for the page,
     * used for {@code %{cms.module.<alias>}%} inside module views. Without it such placeholders render empty.
     */
    public static final String MODULE_LOADER = "moduleLoader";
    /** Extras key for the flash message: a String, or a Map with {@code message} and {@code type} (the CSS class). */
    public static final String CMS_MESSAGE = "__hashtagcms_message__";
    /** Extras key for the flash error message (PHP {@code CacheKeys::CMS_MESSAGE_ERROR}). */
    public static final String CMS_MESSAGE_ERROR = "__hashtagcms_message_error__";

    private static final java.util.regex.Pattern NESTED_MODULE = java.util.regex.Pattern.compile("%\\{cms\\.module\\.([^}]+)\\}%");

    @Value("${htcms.frontend.redirect-with-message-design.css-success:alert alert-primary mb-0 appear}")
    private String messageCssSuccess = "alert alert-primary mb-0 appear";
    @Value("${htcms.frontend.redirect-with-message-design.css-error:alert-danger alert mb-0 appear}")
    private String messageCssError = "alert-danger alert mb-0 appear";
    @Value("${htcms.frontend.redirect-with-message-design.css-error-close-button:fa fa-times}")
    private String messageCssClose = "fa fa-times";
    @Value("${htcms.frontend.redirect-with-message-design.error-close-text:}")
    private String messageCloseText = "";

    static String modulePlaceholder(String alias) {
        return "%{cms.module." + alias + "}%";
    }

    /**
     * PHP {@code LayoutManager::getEssentialsElements()}: {@code <div id='__hashtagcms__'>} holding the flash message
     * (the error one wins) with a close button; empty when there is no message. The message is escaped.
     */
    String flashBanner(Map<String, Object> ex) {
        Object error = ex.get(CMS_MESSAGE_ERROR);
        boolean isError = error != null && !error.toString().isBlank() && !"false".equals(error.toString());
        Object message = isError ? error : ex.get(CMS_MESSAGE);
        String css = isError ? messageCssError : messageCssSuccess;
        if (message instanceof Map<?, ?> map) {
            css = map.get("type") != null ? map.get("type").toString() : css;
            message = map.get("message");
        }
        String inner = "";
        if (message != null && !message.toString().isBlank()) {
            inner = "<div class='" + escapeAttr(css) + "'>" + escape(message.toString())
                    + " <span style='float:right; cursor: pointer' onClick=\"document.getElementById('__hashtagcms__').style.display='none'\" >"
                    + "<i class='" + escapeAttr(messageCssClose) + "'>" + escape(messageCloseText) + "</i></span></div>";
        }
        return "<div id='__hashtagcms__'>" + inner + "</div>";
    }

    /** Extras key for the site config ({@link org.hashtagcms.api.dto.ConfigData}), set by the page controller. */
    public static final String CONFIG_DATA = "__config_data__";

    /** The current request's host, or null outside a request. */
    private static String requestHost() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sra) {
            return sra.getRequest().getServerName();
        }
        return null;
    }

    /** Every module of the page: the hooks' modules, then the modules placed straight in the skeleton. */
    private static List<ModuleData> pageModules(ThemeData theme) {
        List<ModuleData> all = new java.util.ArrayList<>();
        if (theme.getHooks() != null) {
            for (HookDataWithModule hook : theme.getHooks()) {
                if (hook != null && hook.getModules() != null) all.addAll(hook.getModules());
            }
        }
        if (theme.getModules() != null) all.addAll(theme.getModules());
        return all;
    }

    /** Extras key for the festivals showing today (PHP {@code FestivalResource} maps), set by the page controller. */
    public static final String FESTIVALS = "festivals";

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> festivalsOf(Map<String, Object> ex) {
        Object value = ex.get(FESTIVALS);
        if (!(value instanceof List<?> list)) return List.of();
        return (List<Map<String, Object>>) list.stream().filter(Map.class::isInstance).toList();
    }

    private String renderHook(HookDataWithModule hook, MetaData meta, Map<String, Object> ex, FrontendHelper themedHelper) {
        List<ModuleData> modules = hook.getModules();
        if (modules == null || modules.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        modules.stream()
                .sorted(Comparator.comparingInt(ModuleData::getPosition))
                .forEach(m -> sb.append(renderModule(m, meta, ex, themedHelper)));
        return sb.toString();
    }

    private String renderModule(ModuleData module, MetaData meta, Map<String, Object> ex, FrontendHelper themedHelper) {
        return renderModule(module, meta, ex, themedHelper, true);
    }

    /**
     * PHP {@code LayoutManager::getParsedViewData}: a {@code %{cms.module.<alias>}%} printed by a module's view is
     * replaced with that module rendered. The modules come from the {@link #MODULE_LOADER} extra; their own views are
     * not expanded again, as in PHP.
     */
    @SuppressWarnings("unchecked")
    String expandNestedModules(String html, MetaData meta, Map<String, Object> ex, FrontendHelper themedHelper) {
        if (html == null || !html.contains("%{cms.module.")) {
            return html;
        }
        java.util.LinkedHashSet<String> aliases = new java.util.LinkedHashSet<>();
        java.util.regex.Matcher m = NESTED_MODULE.matcher(html);
        while (m.find()) {
            aliases.add(m.group(1).trim());
        }
        if (aliases.isEmpty() || !(ex.get(MODULE_LOADER) instanceof java.util.function.Function<?, ?> loader)) {
            return html;
        }
        List<ModuleData> loaded;
        try {
            loaded = ((java.util.function.Function<List<String>, List<ModuleData>>) loader).apply(List.copyOf(aliases));
        } catch (Exception e) {
            log.warn("[frontend] nested modules {} not loaded: {}", aliases, e.getMessage());
            return html;
        }
        if (loaded == null) {
            return html;
        }
        for (ModuleData module : loaded) {
            if (module != null && module.getAlias() != null) {
                html = html.replace(modulePlaceholder(module.getAlias()), renderModule(module, meta, ex, themedHelper, false));
            }
        }
        return html;
    }

    private String renderModule(ModuleData module, MetaData meta, Map<String, Object> ex, FrontendHelper themedHelper,
                                boolean nested) {
        String viewName = module.getViewName();
        Object moduleData = module.getData();
        if (ex.get(VIEW_OVERRIDES) instanceof Map<?, ?> overrides && viewName != null
                && overrides.get(viewName) instanceof ViewOverride o) {
            viewName = o.viewName();
            moduleData = o.data();
        }
        // A single module must never break the whole page — any failure degrades to an
        // HTML comment (matches PHP's per-module isolation).
        try {
            // Static modules carry their rendered HTML as data — no view template needed.
            if ("Static".equalsIgnoreCase(module.getDataType()) || "no-view-needed".equals(viewName)) {
                Object d = module.getData();
                if (d instanceof CharSequence) {
                    return d.toString();
                }
                if (d instanceof List<?> list) {
                    StringBuilder sb = new StringBuilder();
                    for (Object o : list) {
                        sb.append(o);
                    }
                    return sb.toString();
                }
                return d != null ? d.toString() : "";
            }
            if (viewName == null || viewName.isBlank()) {
                return "";
            }
            String template = "views/fe/" + resolveThemeDir(meta.getTheme()) + "/" + viewName;
            Context ctx = new Context(Locale.ENGLISH);
            ctx.setVariable("data", moduleData);
            ctx.setVariable("moduleProps", module.getModuleProps());
            ctx.setVariable("module", module);
            ctx.setVariable("site", meta.getSite());
            ctx.setVariable("lang", meta.getLang());
            ctx.setVariable("category", meta.getCategory());
            ctx.setVariable("h", themedHelper);
            ctx.setVariable("auth", currentAuth());
            for (PageModelContributor c : contributors) {
                c.forModule(module, meta).forEach(ctx::setVariable);
            }
            ex.forEach(ctx::setVariable);
            String html = templateEngine.process(template, ctx);
            return nested ? expandNestedModules(html, meta, ex, themedHelper) : html;
        } catch (Exception e) {
            log.warn("[frontend] failed to render module '{}' (view '{}'): {}",
                    module.getAlias(), viewName, e.getMessage());
            return "<!-- module " + escape(module.getAlias()) + " (" + escape(viewName) + ") failed to render -->";
        }
    }

    /**
     * Renders the theme's own document template {@code views/fe/<theme>/_layout_/index}, or returns {@code null} when the theme has none (the built-in
     * wrapper is used then). Variables: {@code lang} (the language object), {@code langCode} (its ISO code), {@code dir} ({@code ltr} or {@code rtl}), {@code title}, {@code category}, {@code site},
     * {@code theme}, {@code meta}, {@code headContent} (the theme's head markup), {@code body} and {@code bodyContent} (the skeleton with every module rendered), {@code footerContent},
     * {@code seoHead} (SEO meta tags and the SEO module's head HTML), {@code seoFooter} (its footer HTML),
     * {@code bodyClass}, {@code assetBase}, {@code cssPath}, {@code jsPath}, {@code imgPath}, {@code h}, {@code auth}, whatever the {@link PageModelContributor}
     * beans add, and the caller's extras. {@code body}, {@code headContent}, {@code footerContent}, {@code seoHead} and {@code seoFooter} are HTML:
     * print them with {@code th:utext}.
     */
    private String renderLayout(String themeDir, MetaData meta, FrontendHelper themedHelper, Map<String, Object> ex, String body, String headContent,
                                String footerContent, String title, String bodyClass, String assetBase, String cssPath, String jsPath, String imgPath,
                                String seoHead, String seoFooter) {
        if (templateEngine == null || Boolean.FALSE.equals(layoutPresence.get(themeDir))) {
            return null;
        }
        String template = "views/fe/" + themeDir + "/_layout_/index";
        Context ctx = new Context(Locale.ENGLISH);
        String iso = meta.getLang() != null && meta.getLang().getIsoCode() != null ? meta.getLang().getIsoCode() : "en";
        ctx.setVariable("lang", meta.getLang());          // the language object, as in every module template
        ctx.setVariable("langCode", iso);
        ctx.setVariable("dir", meta.getLang() != null && meta.getLang().getIsRtl() != null && meta.getLang().getIsRtl() == 1 ? "rtl" : "ltr");
        ctx.setVariable("title", title);
        ctx.setVariable("meta", meta);
        ctx.setVariable("site", meta.getSite());
        ctx.setVariable("category", meta.getCategory());
        ctx.setVariable("theme", meta.getTheme());
        ctx.setVariable("headContent", headContent);
        ctx.setVariable("body", body);
        ctx.setVariable("bodyContent", body);             // the built-in "modern" layout's name for it
        ctx.setVariable("footerContent", footerContent);
        ctx.setVariable("seoHead", seoHead);
        ctx.setVariable("seoFooter", seoFooter);
        ctx.setVariable("bodyClass", bodyClass);
        ctx.setVariable("assetBase", assetBase);
        ctx.setVariable("cssPath", cssPath);
        ctx.setVariable("jsPath", jsPath);
        ctx.setVariable("imgPath", imgPath);
        ctx.setVariable("h", themedHelper);
        ctx.setVariable("auth", currentAuth());
        for (PageModelContributor c : contributors) {
            c.forPage(meta).forEach(ctx::setVariable);
        }
        ex.forEach(ctx::setVariable);
        try {
            String html = templateEngine.process(template, ctx);
            layoutPresence.put(themeDir, Boolean.TRUE);
            return html;
        } catch (TemplateInputException e) {
            if (isMissingTemplate(e, template)) {
                layoutPresence.put(themeDir, Boolean.FALSE);
                log.debug("[frontend] theme '{}' has no _layout_/index template: using the built-in document", themeDir);
                return null;
            }
            throw e;
        }
    }

    /**
     * The site theme's own 404 page ({@code views/fe/<directory>/errors/404}), or {@code null} when there is no
     * theme directory or the theme has no such page. Rendered with the same variables as a module ({@code h},
     * {@code auth}, the contributors' page variables) plus {@code category}, the address that was not found.
     *
     * @param themeDirectory the site's theme directory (themes.directory of the site's theme)
     */
    public String renderNotFound(String category, String themeDirectory) {
        if (templateEngine == null || themeDirectory == null || themeDirectory.isBlank()) {
            return null;
        }
        String dir = themeDirectory.trim();
        String assets = themeAssetsBase + "/" + dir;
        Context ctx = new Context(Locale.ENGLISH);
        ctx.setVariable("category", category);
        ctx.setVariable("h", helper.withThemeAssets(assets));
        ctx.setVariable("auth", currentAuth());
        for (PageModelContributor c : contributors) {
            c.forPage(null).forEach(ctx::setVariable);
        }
        String template = "views/fe/" + dir + "/errors/404";
        try {
            return replaceAssetPlaceholders(templateEngine.process(template, ctx), contextPath + "/" + assets, helper.getVersion());
        } catch (TemplateInputException e) {
            if (isMissingTemplate(e, template)) {
                return null;
            }
            throw e;
        }
    }

    /** True when the template could not be found (as opposed to being found and broken): Spring's resolver says so in the message, others via a missing-file cause. */
    private static boolean isMissingTemplate(TemplateInputException e, String template) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.io.FileNotFoundException || t instanceof java.nio.file.NoSuchFileException) {
                return true;
            }
            if (t.getMessage() != null && t.getMessage().contains("Error resolving template [" + template + "]")) {
                return true;
            }
        }
        return false;
    }

    /**
     * View folder for the given theme: its {@code directory} (e.g. {@code modern}), used as
     * {@code views/fe/<dir>/<viewName>}; null when the theme has none.
     */
    String resolveThemeDir(ThemeData themeData) {
        String dir = themeData != null ? themeData.getDirectory() : null;
        return (dir != null && !dir.isBlank()) ? dir.trim() : null;
    }

    /**
     * Asset base for the given theme: {@code <htcms.frontend.theme-assets-base>/<directory>}
     * (default {@code assets/fe/<directory>}); null when the theme has no directory.
     */
    String resolveThemeAssets(ThemeData themeData) {
        String dir = resolveThemeDir(themeData);
        return dir != null ? themeAssetsBase + "/" + dir : null;
    }

    /**
     * Build the {@code lang/platform} link prefix (e.g. {@code en/web}) from the resolved
     * language ISO and platform link-rewrite, falling back to the configured frontend
     * defaults when either is missing. Returns {@code null} only when no prefix can be formed.
     */
    private String buildUrlPrefix(String langIso, String platformLinkRewrite) {
        String lang = (langIso != null && !langIso.isBlank()) ? langIso : defaultLang;
        String platform = (platformLinkRewrite != null && !platformLinkRewrite.isBlank())
                ? platformLinkRewrite : defaultPlatform;
        if ((lang == null || lang.isBlank()) && (platform == null || platform.isBlank())) {
            return null;
        }
        return (lang == null ? "" : lang) + "/" + (platform == null ? "" : platform);
    }

    private String resolveTitle(MetaData meta, Html html) {
        if (html != null && html.getHead() != null && html.getHead().getTitle() != null && !html.getHead().getTitle().isBlank()) {
            return html.getHead().getTitle();
        }
        CategoryData c = meta.getCategory();
        if (c != null) {
            if (c.getMetaTitle() != null && !c.getMetaTitle().isBlank()) {
                return c.getMetaTitle();
            }
            if (c.getTitle() != null && !c.getTitle().isBlank()) {
                return c.getTitle();
            }
        }
        return meta.getSite() != null && meta.getSite().getName() != null ? meta.getSite().getName() : "HashtagCMS";
    }

    /**
     * SEO meta tags: the API's resolved values ({@code html.head.meta}: SEO module, then category)
     * when present, else the category's own description and keywords.
     */
    private String seoMeta(Html html, CategoryData c) {
        CategoryMeta m = html != null && html.getHead() != null ? html.getHead().getMeta() : null;
        String description = m != null ? m.getMetaDescription() : (c != null ? c.getMetaDescription() : null);
        String keywords = m != null ? m.getMetaKeywords() : (c != null ? c.getMetaKeywords() : null);
        String robots = m != null ? m.getMetaRobots() : null;
        String canonical = m != null ? m.getMetaCanonical() : null;
        StringBuilder sb = new StringBuilder();
        if (description != null && !description.isBlank()) {
            sb.append("<meta name=\"description\" content=\"").append(escapeAttr(description)).append("\">\n");
        }
        if (keywords != null && !keywords.isBlank()) {
            sb.append("<meta name=\"keywords\" content=\"").append(escapeAttr(keywords)).append("\">\n");
        }
        if (robots != null && !robots.isBlank()) {
            sb.append("<meta name=\"robots\" content=\"").append(escapeAttr(robots)).append("\">\n");
        }
        if (canonical != null && !canonical.isBlank()) {
            sb.append("<link rel=\"canonical\" href=\"").append(escapeAttr(canonical)).append("\">\n");
        }
        return sb.toString();
    }

    /** Snippets joined in their {@code order}. */
    private static String joinHtml(java.util.List<HtmlContent> parts) {
        if (parts == null || parts.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        parts.stream()
                .filter(p -> p != null && p.getHtml() != null)
                .sorted(java.util.Comparator.comparing(p -> p.getOrder() == null ? 0 : p.getOrder()))
                .forEach(p -> sb.append(p.getHtml()).append("\n"));
        return sb.toString();
    }

    /**
     * Placeholder for the viewer's CSRF token. Templates are rendered outside Spring MVC
     * (and module output may be cached), so Thymeleaf cannot add the token to forms itself.
     * Forms carry {@code <input type="hidden" name="_csrf" value="%{csrf_token}%">} and the
     * layout carries {@code <meta name="csrf-token" content="%{csrf_token}%">} (read by the
     * theme's JS for XHR posts); the token is filled in when the page is assembled.
     */
    static final String CSRF_PLACEHOLDER = "%{csrf_token}%";

    /** The current request's CSRF token, or "" outside a request. */
    private static String currentCsrfToken() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sra) {
            Object token = sra.getRequest().getAttribute(org.springframework.security.web.csrf.CsrfToken.class.getName());
            if (token instanceof org.springframework.security.web.csrf.CsrfToken t) {
                return t.getToken();
            }
        }
        return "";
    }

    /** Current viewer auth state exposed to module templates as {@code auth}. */
    private Map<String, Object> currentAuth() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        boolean loggedIn = a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
        String name = "";
        boolean staff = false;
        if (loggedIn && a.getPrincipal() instanceof CustomUserDetails cud && cud.getUser() != null) {
            name = cud.getUser().getName();
            staff = cud.getUser().getUserType() != null && "Staff".equals(cud.getUser().getUserType().name());
        }
        return Map.of("loggedIn", loggedIn, "name", name != null ? name : "", "staff", staff);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String escapeAttr(String s) {
        return escape(s).replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
