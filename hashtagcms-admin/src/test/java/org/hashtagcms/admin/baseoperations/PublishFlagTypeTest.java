package org.hashtagcms.admin.baseoperations;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Publish toggles write the flag in the field's own type (a Byte into an Integer field threw a 500). */
class PublishFlagTypeTest {

    @Test
    void flagMatchesTheFieldType() {
        assertThat(AddEditOperations.asFieldType(Integer.class, (byte) 1)).isEqualTo(1);
        assertThat(AddEditOperations.asFieldType(int.class, (byte) 0)).isEqualTo(0);
        assertThat(AddEditOperations.asFieldType(Short.class, (byte) 1)).isEqualTo((short) 1);
        assertThat(AddEditOperations.asFieldType(Boolean.class, (byte) 1)).isEqualTo(true);
        assertThat(AddEditOperations.asFieldType(Byte.class, (byte) 1)).isEqualTo((byte) 1);
    }
}
