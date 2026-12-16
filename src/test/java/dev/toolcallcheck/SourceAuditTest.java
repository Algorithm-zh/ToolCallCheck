package dev.toolcallcheck;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SourceAuditTest {
    @TempDir Path directory;

    private String scan(String java) throws Exception {
        Files.writeString(directory.resolve("Example.java"), java);
        Path report = directory.resolve("out.csv");
        SourceAudit.main(new String[]{directory.toString(), report.toString()});
        return Files.readString(report);
    }

    @Test void separatesDirectParametersFromRecordMembersAndContext() throws Exception {
        String csv = scan("""
                package media;
                import org.springframework.ai.tool.annotation.*;
                import org.springframework.ai.chat.model.ToolContext;
                class Music {
                    record Options(@ToolParam(description="Optional") String nested) {}
                    @Tool(description="Optional tool")
                    void play(@ToolParam(description="歌词（可选）") String lyrics,
                              @ToolParam(description="optional", required=false) boolean raw,
                              @Nullable @ToolParam(description="optional") String nullable,
                              ToolContext context, MissingDto unknown) {}
                    void unrelated(@ToolParam(description="optional") String ignored) {}
                }
                """);
        assertEquals(5, csv.lines().count());
        assertTrue(csv.contains("media.Music,play"));
        assertTrue(csv.contains("lyrics,String,implicit,OPTIONAL_TEXT"));
        assertTrue(csv.contains("raw,boolean,false,OPTIONAL_PRIMITIVE"));
        assertTrue(csv.contains("nullable,String,nullable,"));
        assertFalse(csv.contains("nested"));
        assertFalse(csv.contains("context"));
    }

    @Test void distinguishesFrameworksAndIgnoresUnrelatedAnnotations() throws Exception {
        String csv = scan("""
                import dev.langchain4j.agent.tool.P;
                class Outer {
                    class Inner {
                        @dev.langchain4j.agent.tool.Tool
                        void run(@P(value="optional", defaultValue="1") int limit,
                                 @P(required=FLAG) String text,
                                 @P(description="Optional title") String title) {}
                        @dev.langchain4j.agent.tool.Tool void ping() {}
                        @other.Tool void fake() {}
                    }
                }
                """);
        assertTrue(csv.contains("Outer$Inner,run"));
        assertTrue(csv.contains("limit,int,defaulted,"));
        assertTrue(csv.contains("text,String,unknown,"));
        assertTrue(csv.contains("title,String,implicit,OPTIONAL_TEXT"));
        assertTrue(csv.contains("ping"));
        assertFalse(csv.contains("fake"));
    }

    @Test void failsOnInvalidSources() {
        assertThrows(IllegalArgumentException.class, () -> scan("class Broken { void bad( }"));
    }
}
