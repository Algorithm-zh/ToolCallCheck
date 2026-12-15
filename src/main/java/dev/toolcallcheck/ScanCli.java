package dev.toolcallcheck;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import static dev.toolcallcheck.ScanReport.Outcome;
import static dev.toolcallcheck.ScanReport.Request;
import static dev.toolcallcheck.ToolCallCheck.Status;

/** Entry point for the Maven action. Only load classes that declare supported tools. */
public final class ScanCli {
    private ScanCli() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Expected classes and output directories");
        var report = scan(Path.of(args[0]), System.getenv().getOrDefault("TCC_PACKAGE", ""),
                System.getenv().getOrDefault("TCC_OPTIONAL", ""));
        report.write(Path.of(args[1]));
        System.out.printf("ToolCallCheck: %d passed, %d failed, %d skipped, %d errors%n",
                report.passed(), report.failed(), report.skipped(), report.errors().size());
        if (!report.ok()) System.exit(1);
    }

    static ActionReport scan(Path classes, String packageName, String optional) throws IOException {
        var results = new ArrayList<ActionReport.Result>();
        var errors = new ArrayList<String>();
        var rules = new TreeSet<String>();
        optional.lines().map(String::strip).filter(s -> !s.isEmpty()).forEach(rules::add);
        String prefix = packageName.isBlank() ? "" : packageName.strip() + ".";
        if (Files.isDirectory(classes)) {
            try (var paths = Files.walk(classes)) {
                for (Path path : paths.filter(p -> p.toString().endsWith(".class")).sorted().toList()) {
                    var reader = new ClassReader(Files.readAllBytes(path));
                    String name = reader.getClassName().replace('/', '.');
                    if (!name.startsWith(prefix)) continue;
                    var index = new ToolIndex();
                    reader.accept(index, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    if (index.methods == 0) continue;
                    try {
                        var type = Class.forName(name, false, ScanCli.class.getClassLoader());
                        var scan = ToolCallCheck.scan(type);
                        if (index.methods != scan.tools().size()) errors.add(name + " has unresolved tool annotations");
                        for (var tool : scan.tools()) results.add(check(name + "#" + tool.method(), tool, rules));
                    } catch (ClassNotFoundException | LinkageError | RuntimeException ex) {
                        errors.add(name + " could not be scanned: " + ex);
                    }
                }
            }
        }
        if (results.isEmpty()) errors.add("No @Tool methods scanned. Check the module, package and dependencies.");
        for (String rule : rules) errors.add("Unmatched optional field: " + rule);
        return new ActionReport(results, errors);
    }

    private static ActionReport.Result check(String name, ScanReport.ToolResult tool, Set<String> rules) {
        Map<String, Request> failures = new LinkedHashMap<>(tool.failures());
        if (!rules.isEmpty() && tool.outcome() != Outcome.SKIPPED) {
            var seed = ToolCallCheck.object(tool.seed());
            seed.fieldNames().forEachRemaining(field -> {
                if (!rules.remove(name + "." + field)) return;
                var omitted = seed.deepCopy();
                omitted.remove(field);
                var input = omitted.toString();
                var trial = tool.requests().stream().filter(r -> r.input().equals(input)).findFirst().orElseThrow();
                if (trial.status() != Status.BOUND) failures.putIfAbsent(field, trial);
            });
        }
        return new ActionReport.Result(name, failures.isEmpty() ? tool.outcome() : Outcome.FAILED, tool.detail(), failures);
    }

    private static final class ToolIndex extends ClassVisitor {
        int methods;

        ToolIndex() {
            super(Opcodes.ASM9);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor,
                                         String signature, String[] exceptions) {
            if ((access & Opcodes.ACC_SYNTHETIC) != 0) return null;
            return new MethodVisitor(Opcodes.ASM9) {
                private boolean counted;

                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    String annotation = Type.getType(descriptor).getClassName();
                    if (!counted && visible && (ToolBinding.SPRING.equals(annotation)
                            || ToolBinding.LANGCHAIN.equals(annotation))) {
                        methods++;
                        counted = true;
                    }
                    return null;
                }
            };
        }
    }
}
