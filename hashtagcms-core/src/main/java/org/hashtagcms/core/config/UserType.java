package org.hashtagcms.core.config;

public enum UserType {
    Visitor("Visitor"),
    Staff("Staff");

    private String val;

    UserType(final String val) {
        this.val = val;
    }
}
