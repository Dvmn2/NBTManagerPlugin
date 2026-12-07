package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RichTextTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @BeforeEach
    void resetTags() {
        RichText.configure(Set.of());
    }

    @Test
    void lineBreakTagAddsALoreLine() {
        assertEquals(2, RichText.parseLore(List.of("a<br>b"), false).size());
    }

    @Test
    void everyEditorLineIsOneLoreLine() {
        List<Component> lore = RichText.parseLore(List.of("<red>first", "second</red>", "third"), false);
        assertEquals(List.of("first", "second", "third"), lore.stream().map(PLAIN::serialize).toList());
    }

    @Test
    void serializedLoreParsesBackToTheSameLook() {
        List<String> lines = List.of("<red>Hello <bold>world", "still bold</bold> red", "<green>plain</green>");
        List<Component> stored = RichText.parseLore(lines, true);
        List<String> written = LoreSerializer.serialize(stored, true);
        List<Component> again = RichText.parseLore(written, true);
        assertEquals(look(stored), look(again));
    }

    @Test
    void gradientRunsAreFoldedIntoOneTag() {
        List<Component> stored = RichText.parseLore(List.of("<gradient:#ff0000:#0000ff>abcdefgh</gradient>"), true);
        List<String> written = LoreSerializer.serialize(stored, true);
        assertTrue(written.get(0).contains("<gradient:"), written.get(0));
        assertEquals("abcdefgh", PLAIN.serialize(RichText.parseLore(written, true).get(0)));
    }

    @Test
    void tagsThatAreNotAllowedStayPlainText() {
        String source = "<click:run_command:/say hi>text</click>";
        assertFalse(hasClick(RichText.parse(source, RichText.Kind.LORE, false)));
    }

    @Test
    void tagsThatAreAllowedAreUnderstood() {
        RichText.configure(Set.of("click"));
        String source = "<click:run_command:/say hi>text</click>";
        assertTrue(hasClick(RichText.parse(source, RichText.Kind.LORE, false)));
    }

    @Test
    void coreTagsWorkWithoutConfiguration() {
        Component component = RichText.parse("<red>x</red>", RichText.Kind.LORE, false);
        assertEquals("x", PLAIN.serialize(component));
        assertFalse(look(List.of(component)).get(0).contains("color=null"));
    }

    @Test
    void optionalTagNamesAreListed() {
        assertTrue(RichText.optionalTags().contains("click"));
        assertFalse(RichText.optionalTags().contains("color"));
    }

    @Test
    void translatableNameCanBeReadWhenTheTagIsNotAllowed() {
        Component name = Component.translatable("item.minecraft.iron_ingot").append(Component.text(" [Laptop]"));
        String written = RichText.serialize(name, RichText.Kind.CUSTOM_NAME, true);
        assertTrue(written.contains("item.minecraft.iron_ingot"), written);
        assertTrue(written.endsWith(" [Laptop]"), written);
    }

    @Test
    void translatableLoreLineCanBeRead() {
        List<String> lines = LoreSerializer.serialize(List.of(Component.translatable("item.minecraft.stick")), true);
        assertTrue(lines.get(0).contains("item.minecraft.stick"), lines.get(0));
    }

    @Test
    void componentWithoutTagIsWrittenAsPlainText() {
        Component selector = Component.selector("@p");
        String written = RichText.serialize(selector, RichText.Kind.CUSTOM_NAME, true);
        assertFalse(written.contains("<selector"), written);
    }

    private static boolean hasClick(Component component) {
        if (component.clickEvent() != null) {
            return true;
        }
        for (Component child : component.children()) {
            if (hasClick(child)) {
                return true;
            }
        }
        return false;
    }

    /** One entry per visible character: the character with the color and decorations it is shown with. */
    private static List<String> look(List<Component> lines) {
        List<String> result = new ArrayList<>();
        for (Component line : lines) {
            StringBuilder out = new StringBuilder();
            collect(line, Style.empty(), out);
            result.add(out.toString());
        }
        return result;
    }

    private static void collect(Component component, Style inherited, StringBuilder out) {
        Style style = inherited.merge(component.style());
        if (component instanceof TextComponent text) {
            for (char c : text.content().toCharArray()) {
                out.append(c).append('{').append("color=").append(style.color())
                        .append(",b=").append(style.decoration(TextDecoration.BOLD))
                        .append(",i=").append(style.decoration(TextDecoration.ITALIC))
                        .append('}');
            }
        }
        for (Component child : component.children()) {
            collect(child, style, out);
        }
    }
}
