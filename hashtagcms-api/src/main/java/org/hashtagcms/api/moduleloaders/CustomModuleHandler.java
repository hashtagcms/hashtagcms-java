package org.hashtagcms.api.moduleloaders;

/**
 * Marks a Spring bean whose methods may feed a {@code Custom} module (PHP {@code Class@method}
 * in the module's {@code data_handler}).
 *
 * <p>Set the handler to {@code beanName@method} or {@code fully.qualified.Class@method}. The
 * method takes the module and its parsed {@code service_params}, and returns the module data:
 *
 * <pre>{@code
 * @Component("weather")
 * public class WeatherHandler implements CustomModuleHandler {
 *     public Map<String, Object> today(Module module, Map<String, String> params) { ... }
 * }
 * // data_handler: weather@today   service_params: city=Pune&units=metric
 * }</pre>
 *
 * Only beans that implement this interface can be called, so a module row can never run an
 * arbitrary class.
 */
public interface CustomModuleHandler {
}
