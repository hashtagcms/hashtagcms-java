package org.hashtagcms.admin.util.validation;

/**
 * The name a validation message calls a field by, as Laravel words it: {@code lang_page_content} is "page content",
 * {@code iso_code_num} is "iso code num". The {@code lang_} prefix only says which table the form saves the value to.
 */
public final class FieldLabel {

    private FieldLabel() {
    }

    public static String of(String field) {
        if (field == null) {
            return "";
        }
        String label = field.trim();
        if (label.startsWith("lang_") && label.length() > 5) {
            label = label.substring(5);
        }
        if (label.endsWith("[]")) {
            label = label.substring(0, label.length() - 2);
        }
        label = label.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').replace('.', ' ').trim().toLowerCase(java.util.Locale.ROOT);
        return label.isEmpty() ? field : label;
    }
}
