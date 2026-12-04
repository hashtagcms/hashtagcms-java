package org.hashtagcms.core.eloquent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public class Inflector {
    private static final Map<Pattern, String> singularRules = new LinkedHashMap<>();

    static {
        singularRules.put(Pattern.compile("(?i)children$"), "child");
        singularRules.put(Pattern.compile("(?i)people$"), "person");
        singularRules.put(Pattern.compile("(?i)categories$"), "category");
        singularRules.put(Pattern.compile("(?i)databases$"), "database");
        singularRules.put(Pattern.compile("(?i)(movie|status)s$"), "$1");
        singularRules.put(Pattern.compile("(?i)([^aeiouy]|qu)ies$"), "$1y");
        singularRules.put(Pattern.compile("(?i)s$"), "");
    }

    public static String toSingular(String word) {
        if (word == null || word.isEmpty()) {
            return word;
        }

        for (Map.Entry<Pattern, String> rule : singularRules.entrySet()) {
            if (rule.getKey().matcher(word).find()) {
                return rule.getKey().matcher(word).replaceAll(rule.getValue());
            }
        }
        return word;
    }

}