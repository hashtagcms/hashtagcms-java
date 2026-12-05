package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.moduleloaders.CustomModuleHandler;
import org.hashtagcms.core.model.Module;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP getCustomModule: data_handler "target@method" feeds the module from a declared handler bean. */
class CustomModuleLoaderTest {

    public static class Weather implements CustomModuleHandler {
        public Map<String, Object> today(Module module, Map<String, String> params) {
            return Map.of("city", params.get("city"), "alias", module.getAlias());
        }

        public String boom(Module module) {
            throw new IllegalStateException("down");
        }
    }

    /** A bean that is not a CustomModuleHandler: never callable from a module row. */
    public static class Secret {
        public String reveal() {
            return "secret";
        }
    }

    private final CustomModuleLoader loader = new CustomModuleLoader();

    CustomModuleLoaderTest() {
        StaticApplicationContext ctx = new StaticApplicationContext();
        ctx.registerSingleton("weather", Weather.class);
        ctx.registerSingleton("secret", Secret.class);
        ctx.refresh();
        ReflectionTestUtils.setField(loader, "applicationContext", ctx);
    }

    private static Module module(String params) {
        Module m = new Module();
        m.setAlias("WEATHER");
        m.setServiceParams(params);
        return m;
    }

    @Test
    void callsTheHandlerWithParsedParams() {
        Object data = loader.callHandler("weather@today", module("city=Pune%20West&units=metric"));
        assertThat(data).isEqualTo(Map.of("city", "Pune West", "alias", "WEATHER"));
    }

    @Test
    void findsTheHandlerByClassNameToo() {
        Object data = loader.callHandler(Weather.class.getName() + "@today", module("city=Delhi"));
        assertThat(data).isEqualTo(Map.of("city", "Delhi", "alias", "WEATHER"));
    }

    @Test
    void undeclaredBeansMissingMethodsAndFailuresGiveNoData() {
        assertThat(loader.callHandler("secret@reveal", module(null))).isNull();
        assertThat(loader.callHandler("java.lang.Runtime@exec", module(null))).isNull();
        assertThat(loader.callHandler("weather@nope", module(null))).isNull();
        assertThat(loader.callHandler("weather@boom", module(null))).isNull();
    }

    @Test
    void parsesServiceParamsLikePhpParseStr() {
        assertThat(CustomModuleLoader.parseParams("a=1&b=&c")).containsEntry("a", "1").containsEntry("b", "").containsEntry("c", "");
        assertThat(CustomModuleLoader.parseParams(null)).isEmpty();
    }
}
