package net.dvmn2.nbtmanagerplugin.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TagNestingTest {

    @Test
    void plainTextIsUnchanged() {
        assertEquals("just text", TagNesting.normalize("just text"));
        assertEquals("a < b", TagNesting.normalize("a < b"));
    }

    @Test
    void properlyNestedTagsAreUnchanged() {
        String source = "<bold><red>a</red></bold>b";
        assertEquals(source, TagNesting.normalize(source));
    }

    @Test
    void escapedBracketIsNotATag() {
        String source = "\\<bold>text";
        assertEquals(source, TagNesting.normalize(source));
    }

    @Test
    void closingTagClosesOnlyItsOwnTag() {
        assertEquals("<bold><white>a</white></bold><white>b",
                TagNesting.normalize("<bold><white>a</bold>b"));
    }
}
