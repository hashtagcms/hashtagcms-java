package org.hashtagcms.support.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Validation and clean-up for the public contact and newsletter forms, shared by the headless API and the
 * frontend form endpoints. Mirrors PHP {@code CommonLogic::getContactRules()}, {@code getSubscriberRules()} and
 * the {@code sanitize()} call in {@code saveContact()}.
 *
 * <p>The validators return Laravel-style errors: field name to a list of messages, empty when the input is valid.</p>
 */
public final class PublicFormRules {

    /** PHP {@code max:255} on name and email. */
    public static final int MAX_TEXT = 255;
    /** PHP {@code max:16} on phone. */
    public static final int MAX_PHONE = 16;

    /** A plain address check (local part, one {@code @}, a domain with a dot), close to Laravel's {@code email} rule. */
    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");

    /** PHP {@code sanitize()}: removes script blocks, also with an encoded {@code /}. */
    private static final Pattern SCRIPT_BLOCK = Pattern.compile(
            "(script.*?(?:/|&#47;|&#x0002F;)script)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);

    /** Any HTML tag, also an unclosed one at the end. */
    private static final Pattern TAG = Pattern.compile("<[^>]*>?", Pattern.DOTALL);

    private PublicFormRules() {
    }

    /** PHP {@code getContactRules()}: name, email and comment required; name/email max 255; phone max 16. */
    public static Map<String, List<String>> validateContact(String name, String email, String phone, String comment) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        requiredMax(errors, "name", name, MAX_TEXT);
        email(errors, email);
        if (phone != null && phone.length() > MAX_PHONE) {
            add(errors, "phone", "The phone may not be greater than " + MAX_PHONE + " characters.");
        }
        if (isBlank(comment)) {
            add(errors, "comment", "The comment field is required.");
        }
        return errors;
    }

    /** PHP {@code getSubscriberRules()}: email required, valid, max 255. */
    public static Map<String, List<String>> validateSubscriber(String email) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        email(errors, email);
        return errors;
    }

    /** True when {@code value} is a valid email address of at most 255 characters. */
    public static boolean isValidEmail(String value) {
        return value != null && value.length() <= MAX_TEXT && EMAIL.matcher(value).matches();
    }

    /** PHP {@code sanitize()}: the text without script blocks; null stays null. */
    public static String sanitize(String value) {
        return value == null ? null : SCRIPT_BLOCK.matcher(value).replaceAll("");
    }

    /**
     * PHP {@code CommonLogic::plainText()}: a public form is plain text, and the admin lists show these values as
     * HTML, so script blocks and every tag are removed and the rest is trimmed; null stays null.
     */
    public static String plainText(String value) {
        return value == null ? null : TAG.matcher(sanitize(value)).replaceAll("").trim();
    }

    private static void email(Map<String, List<String>> errors, String email) {
        if (isBlank(email)) {
            add(errors, "email", "The email field is required.");
        } else if (email.length() > MAX_TEXT) {
            add(errors, "email", "The email may not be greater than " + MAX_TEXT + " characters.");
        } else if (!EMAIL.matcher(email).matches()) {
            add(errors, "email", "The email must be a valid email address.");
        }
    }

    private static void requiredMax(Map<String, List<String>> errors, String field, String value, int max) {
        if (isBlank(value)) {
            add(errors, field, "The " + field + " field is required.");
        } else if (value.length() > max) {
            add(errors, field, "The " + field + " may not be greater than " + max + " characters.");
        }
    }

    private static void add(Map<String, List<String>> errors, String field, String message) {
        errors.computeIfAbsent(field, k -> new ArrayList<>()).add(message);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
