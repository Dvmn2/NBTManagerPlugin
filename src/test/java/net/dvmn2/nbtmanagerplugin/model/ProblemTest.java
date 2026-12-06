package net.dvmn2.nbtmanagerplugin.model;

import net.dvmn2.nbtmanagerplugin.Lang;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProblemTest {

    @Test
    void idsAreUniqueAndPositive() {
        Set<Integer> seen = new HashSet<>();
        for (EditProblem problem : EditProblem.values()) {
            assertTrue(problem.getId() > 0, problem.name());
            assertTrue(seen.add(problem.getId()), problem.name());
            assertEquals(problem, EditProblem.fromId(problem.getId()));
        }
        assertNull(EditProblem.fromId(0));
        assertNull(EditProblem.fromId(9999));
    }

    @Test
    void longValuesAreCut() {
        Problem problem = Problem.of(EditProblem.RARITY_UNKNOWN, "x".repeat(500));
        assertEquals(Problem.MAX_ARG_CHARS, problem.args().get(0).length());
    }

    @Test
    void extraValuesAreDropped() {
        Problem problem = Problem.of(EditProblem.DATA_VALUE_INVALID, 1, 2, 3, 4, 5, 6);
        assertEquals(Problem.MAX_ARGS, problem.args().size());
    }

    @Test
    void everyProblemHasAMessageInBothLanguages() {
        for (String language : new String[] {"ru", "en"}) {
            Lang.setLanguage(language);
            for (EditProblem code : EditProblem.values()) {
                String text = PlainTextComponentSerializer.plainText()
                        .serialize(Lang.problem(Problem.of(code, "v0", "v1", "v2", "v3"), null));
                assertFalse(text.isBlank(), code + " " + language);
                assertFalse(text.contains("<a"), code + " " + language + ": " + text);
            }
        }
        Lang.setLanguage("auto");
    }
}
