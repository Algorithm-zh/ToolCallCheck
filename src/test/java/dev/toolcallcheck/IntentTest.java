package dev.toolcallcheck;

import java.util.Set;
import org.junit.jupiter.api.Test;

import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static dev.toolcallcheck.ToolCallCheck.Verdict.*;
import static org.junit.jupiter.api.Assertions.*;

class IntentTest {
    static final String MISSING = "{\"id\":\"7\"}";
    static final String CLEAR = "{\"id\":\"7\",\"parentId\":null}";
    static final String MUSIC = "{\"prompt\":\"Jazz\",\"lyrics\":\"la\",\"instrumental\":true}";
    static final String MODEL = """
            {"prompt":"cat","imageUrl":"sample.jpg","model":"basic","enableTexture":true,"enablePbr":false}""";

    @Test
    void nullAndAbsentRequireDifferentPermissions() {
        var check = ToolCallCheck.inspect(Examples.class, "update");
        var result = check.distinguish(MISSING, CLEAR);
        assertEquals(BOUND, result.left().status());
        assertEquals(SCHEMA_REJECTED, result.right().status());
        assertEquals(UNCOMPARABLE, result.verdict());
        assertThrows(AssertionError.class, result::requireDistinct);
    }

    @Test
    void nullableOverrideExposesLossWithoutChangingOriginal() {
        var check = ToolCallCheck.inspect(Examples.class, "update");
        var nullable = check.allowExplicitNull("parentId");
        var pair = nullable.distinguish(MISSING, CLEAR);
        assertEquals(COLLISION, pair.verdict());
        assertTrue(pair.left().arguments().containsKey("parentId"));
        assertNull(pair.left().arguments().get("parentId"));
        assertEquals(pair.left().arguments(), pair.right().arguments());
        assertThrows(AssertionError.class, pair::requireDistinct);
        assertEquals(SCHEMA_REJECTED, check.probe(CLEAR).status());
        assertThrows(IllegalArgumentException.class, () -> check.allowExplicitNull("typo"));
    }

    @Test
    void controlPreservesIntent() {
        var check = ToolCallCheck.inspect(Examples.class, "explicit");
        var pair = check.distinguish("{\"id\":\"7\",\"action\":\"KEEP\"}", "{\"id\":\"7\",\"action\":\"CLEAR\"}");
        assertEquals(DISTINCT, pair.verdict());
        pair.requireDistinct();
        assertEquals(Examples.ParentAction.CLEAR, pair.right().arguments().get("action"));
    }

    @Test
    void twoValidIntegersCanCollapseToOneDouble() {
        var check = ToolCallCheck.inspect(Examples.class, "lossy");
        var pair = check.distinguish("{\"id\":9007199254740992}", "{\"id\":9007199254740993}");
        assertEquals(COLLISION, pair.verdict());
        ToolCallCheck.inspect(Examples.class, "exact")
                .distinguish("{\"id\":\"9007199254740992\"}", "{\"id\":\"9007199254740993\"}").requireDistinct();
    }

    @Test
    void neverCountDuplicateInputsOrBindingErrorsAsCollisions() {
        var check = ToolCallCheck.inspect(Examples.class, "update");
        assertThrows(IllegalArgumentException.class, () -> check.distinguish(MISSING, " " + MISSING));
        var pair = ToolCallCheck.inspect(ToolCallCheckTest.Orders.class, "find")
                .distinguish(MISSING, "{\"id\":\"8\"}");
        assertEquals(BINDING_FAILED, pair.left().status());
        assertEquals(UNCOMPARABLE, pair.verdict());
    }

    @Test
    void probeEachFieldIndependently() {
        var check = ToolCallCheck.inspect(Examples.class, "music");
        var cases = check.omissions(MUSIC);
        assertEquals(Set.of("instrumental", "prompt", "lyrics"), cases.keySet());
        assertEquals(SCHEMA_REJECTED, cases.get("lyrics").status());
        assertEquals(BOUND, ToolCallCheck.inspect(Examples.class, "optionalLyrics")
                .omissions(MUSIC).get("lyrics").status());
        assertEquals(SCHEMA_REJECTED, ToolCallCheck.inspect(Examples.class, "model3d")
                .omissions(MODEL).get("imageUrl").status());
        assertThrows(IllegalArgumentException.class, () -> check.omissions("{}"));
    }

    @Test
    void businessMayRequireAnOmissionEvenIfTheSchemaDisallowsIt() {
        var music = ToolCallCheck.inspect(Examples.class, "music");
        var failure = assertThrows(AssertionError.class, () -> music.verify(MUSIC, "lyrics"));
        assertTrue(failure.getMessage().contains("SCHEMA_REJECTED"));
        assertTrue(failure.getMessage().contains("lyrics"));
        var corrected = ToolCallCheck.inspect(Examples.class, "optionalLyrics");
        corrected.verify(MUSIC, "lyrics");
        assertThrows(IllegalArgumentException.class, () -> corrected.verify(MUSIC, "unknown"));
        assertThrows(IllegalArgumentException.class, () -> corrected.verify(
                "{\"prompt\":\"Jazz\",\"instrumental\":true}", "lyrics"));
    }

    @Test
    void verifyUsesOnlySchemaAdmissibleOmissions() {
        String seed = "{\"id\":\"7\",\"detail\":false}";
        var fail = assertThrows(AssertionError.class, () -> ToolCallCheck.inspect(ToolCallCheckTest.Orders.class, "find")
                .verify(seed));
        assertTrue(fail.getMessage().contains("detail"));
        assertTrue(fail.getMessage().contains(MISSING));
        ToolCallCheck.inspect(ToolCallCheckTest.Orders.class, "boxed").verify(seed);
    }
}
