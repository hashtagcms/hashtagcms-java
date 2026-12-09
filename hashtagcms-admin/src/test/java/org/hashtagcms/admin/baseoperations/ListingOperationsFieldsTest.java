package org.hashtagcms.admin.baseoperations;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.admin.baseoperations.dto.DataField;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ListingOperationsFieldsTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void testExtractColumnKey() {
        assertThat(ListingOperations.extractColumnKey("id")).isEqualTo("id");
        assertThat(ListingOperations.extractColumnKey("  media_type  ")).isEqualTo("media_type");
        assertThat(ListingOperations.extractColumnKey("lang.name as name")).isEqualTo("lang.name as name");

        // Map descriptor
        Map<String, Object> imgMap = Map.of("label", "image", "key", "path", "isImage", true, "width", "50");
        assertThat(ListingOperations.extractColumnKey(imgMap)).isEqualTo("path");

        Map<String, Object> tagMap = Map.of("label", "Tags", "key", "tag.name", "showAllScopes", true);
        assertThat(ListingOperations.extractColumnKey(tagMap)).isEqualTo("tag.name");

        // Map with label fallback
        assertThat(ListingOperations.extractColumnKey(Map.of("label", "title"))).isEqualTo("title");

        // DataField instance
        DataField imgField = DataField.image("image", "path", "50");
        assertThat(ListingOperations.extractColumnKey(imgField)).isEqualTo("path");

        DataField scopeField = DataField.scope("Tags", "tag.name");
        assertThat(ListingOperations.extractColumnKey(scopeField)).isEqualTo("tag.name");
    }

    @Test
    void testExtractSelectColumns() {
        List<Object> fields = List.of(
                "id",
                Map.of("label", "image", "key", "path", "isImage", true, "width", "50"),
                "media_type",
                "group_name",
                DataField.scope("Tags", "tag.name"),
                "media_key"
        );

        List<String> selectCols = ListingOperations.extractSelectColumns(fields);
        assertThat(selectCols).containsExactly("id", "path", "media_type", "group_name", "tag.name", "media_key");
    }

    @Test
    void selectColumnsDropTheHeadingAlias() {
        // City list: the Zone column reads row.zone.name, so the SELECT must not rename it.
        List<String> cols = ListingOperations.extractSelectColumns(
                List.of("id", "name", "country.name", "zone.name as Zone", "category.link_rewrite AS category"));
        assertThat(cols).containsExactly("id", "name", "country.name", "zone.name", "category.link_rewrite");
    }

    @Test
    void testDataFieldBuilderAndSerialization() throws Exception {
        DataField img = DataField.image("image", "path", "50");
        assertThat(img.getLabel()).isEqualTo("image");
        assertThat(img.getKey()).isEqualTo("path");
        assertThat(img.getIsImage()).isTrue();
        assertThat(img.getWidth()).isEqualTo("50");

        Map<String, Object> map = img.toMap();
        assertThat(map).containsEntry("label", "image")
                .containsEntry("key", "path")
                .containsEntry("isImage", true)
                .containsEntry("width", "50");

        String json = objectMapper.writeValueAsString(img);
        assertThat(json).contains("\"label\":\"image\"")
                .contains("\"key\":\"path\"")
                .contains("\"isImage\":true")
                .contains("\"width\":\"50\"");
        // Non-null serialization ensures unset fields like height are omitted
        assertThat(json).doesNotContain("height");
    }

    @Test
    void testDataFieldScope() {
        DataField scope = DataField.scope("Tags", "tag.name");
        assertThat(scope.getLabel()).isEqualTo("Tags");
        assertThat(scope.getKey()).isEqualTo("tag.name");
        assertThat(scope.getShowAllScopes()).isTrue();

        Map<String, Object> map = scope.toMap();
        assertThat(map).containsEntry("label", "Tags")
                .containsEntry("key", "tag.name")
                .containsEntry("showAllScopes", true);
    }
}
