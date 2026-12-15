package dev.toolcallcheck;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in check against Microsoft's unmodified TravelTools.java. See README for the pinned revision. */
class TravelToolsIT {
    @Test
    void probeUpstreamMethods(@TempDir Path classes) throws Exception {
        PinnedSources.compile(classes, "TravelTools.java");
        try (var loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, getClass().getClassLoader())) {
            var methods = Map.of("OwnFlights", "searchOwnFlights", "PartnerAirlines", "searchPartnerFlights",
                    "Trains", "searchTrains");
            for (var entry : methods.entrySet()) {
                Class<?> owner = loader.loadClass("com.example.springai.agents.showcase.TravelTools$" + entry.getKey());
                var scan = ToolCallCheck.scan(owner);
                scan.verify();
                assertEquals(1, scan.tools().size());
                assertEquals(3, scan.tools().get(0).requests().size());
                var check = ToolCallCheck.inspect(owner, entry.getValue());
                String input = "{\"from\":\"上海\",\"to\":\"北京\"}";
                var observation = check.probe(input);
                assertEquals(BOUND, observation.status());
                assertEquals(Map.of("from", "上海", "to", "北京"), observation.arguments());
                var omissions = check.omissions(input);
                assertEquals(2, omissions.size());
                assertTrue(omissions.values().stream().allMatch(o -> o.status() == SCHEMA_REJECTED));
                System.out.println(entry.getValue() + " | BOUND | missing from / to correctly rejected");
            }
        }
    }
}
