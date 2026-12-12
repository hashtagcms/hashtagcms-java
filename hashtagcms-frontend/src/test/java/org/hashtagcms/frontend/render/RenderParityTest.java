package org.hashtagcms.frontend.render;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP parity pieces of the page render: the scripts/styles stack (@push) and the Lottie player tag. */
class RenderParityTest {

    @Test
    void pushedScriptsAndStylesLeaveTheBodyInOrder() {
        Map<String, StringBuilder> stacks = new LinkedHashMap<>();
        String body = "<p>a</p><script data-stack=\"scripts\">one()</script><div>b</div>"
                + "<link rel=\"stylesheet\" data-stack=\"styles\" href=\"x.css\"/><script>stay()</script>"
                + "<script type=\"module\" data-stack=\"scripts\">two()</script>";
        String out = PageRenderer.extractStacks(body, stacks);

        assertThat(out).isEqualTo("<p>a</p><div>b</div><script>stay()</script>");
        assertThat(PageRenderer.stack(stacks, "scripts"))
                .isEqualTo("<script>one()</script>\n<script type=\"module\">two()</script>\n");
        assertThat(PageRenderer.stack(stacks, "styles")).isEqualTo("<link rel=\"stylesheet\" href=\"x.css\">\n");
        assertThat(PageRenderer.stack(stacks, "nothing")).isEmpty();
    }

    @Test
    void lottiePlayerTakesAnyAttributeAndSkipsEmptyStyles() {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("autoplay", true);
        attributes.put("loop", false);
        attributes.put("speed", 1.5);
        attributes.put("renderer", "svg");
        attributes.put("background", "");
        Map<String, Object> styles = new LinkedHashMap<>();
        styles.put("width", "100%");
        styles.put("zIndex", 10);
        styles.put("top", null);
        styles.put("left", "");

        String tag = new FrontendHelper().lottiePlayer("lottiePlayer_3", "/media/a.json", attributes, styles);

        assertThat(tag).isEqualTo("<dotlottie-player id=\"lottiePlayer_3\" src=\"/media/a.json\" autoplay speed=\"1.5\""
                + " renderer=\"svg\" style=\"width:100%;z-index:10;\"></dotlottie-player>");
    }
}
