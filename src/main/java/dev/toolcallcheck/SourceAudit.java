package dev.toolcallcheck;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;

/** JDK-only, parse-only index. Findings are review candidates, never runtime verdicts. */
public final class SourceAudit {
    private static final String SPRING = "org.springframework.ai.tool.annotation.";
    private static final String LANGCHAIN = "dev.langchain4j.agent.tool.";
    private static final Pattern OPTIONAL = Pattern.compile("(?i)\\boptional\\b|可选|非必填|可留空|可以省略|可省略");

    private SourceAudit() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Expected source directory and output CSV");
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        Path output = Path.of(args[1]).toAbsolutePath();
        var rows = new ArrayList<String>();
        rows.add("file,line,framework,owner,method,methodLine,parameter,type,presence,finding");
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = Files.walk(root);
             var manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            var sources = files.filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
                    .sorted().toList();
            if (sources.isEmpty()) throw new IllegalArgumentException("No Java sources in " + root);
            var task = (JavacTask) compiler.getTask(null, manager, diagnostics, List.of("-proc:none"),
                    null, manager.getJavaFileObjectsFromPaths(sources));
            var positions = Trees.instance(task).getSourcePositions();
            for (var unit : task.parse()) {
                String file = root.relativize(Path.of(unit.getSourceFile().toUri())).toString().replace('\\', '/');
                new Methods(unit, positions, file, rows).scan(unit, null);
            }
        }
        var errors = diagnostics.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                .map(Object::toString).limit(5).collect(Collectors.joining("\n"));
        if (!errors.isEmpty()) throw new IllegalArgumentException(errors);
        Files.createDirectories(output.getParent());
        Files.writeString(output, String.join("\n", rows) + "\n");
    }

    private static final class Methods extends TreeScanner<Void, Void> {
        private final CompilationUnitTree unit;
        private final SourcePositions positions;
        private final String file;
        private final List<String> rows;
        private final Set<String> imports;
        private final ArrayDeque<String> owners = new ArrayDeque<>();

        Methods(CompilationUnitTree unit, SourcePositions positions, String file, List<String> rows) {
            this.unit = unit;
            this.positions = positions;
            this.file = file;
            this.rows = rows;
            this.imports = unit.getImports().stream().map(i -> i.getQualifiedIdentifier().toString())
                    .collect(Collectors.toSet());
        }

        @Override
        public Void visitClass(ClassTree type, Void unused) {
            owners.addLast(type.getSimpleName().toString());
            super.visitClass(type, unused);
            owners.removeLast();
            return null;
        }

        @Override
        public Void visitMethod(MethodTree method, Void unused) {
            for (var annotation : method.getModifiers().getAnnotations()) {
                String name = annotation.getAnnotationType().toString();
                boolean spring = matches(name, SPRING + "Tool");
                if (!spring && !matches(name, LANGCHAIN + "Tool")) continue;
                int count = 0;
                for (var param : method.getParameters()) {
                    if (injected(param, spring)) continue;
                    add(method, param, spring);
                    count++;
                }
                if (count == 0) add(method, null, spring);
            }
            // Local classes inside method bodies are outside the discovery scope.
            return null;
        }

        private boolean matches(String name, String target) {
            if (name.equals(target)) return true;
            int split = target.lastIndexOf('.') + 1;
            if (!name.equals(target.substring(split))) return false;
            if (imports.contains(target)) return true;
            if (imports.stream().anyMatch(i -> i.endsWith("." + name))) return false;
            return imports.contains(target.substring(0, split) + "*")
                    || target.substring(0, split - 1).equals(String.valueOf(unit.getPackageName()));
        }

        private boolean injected(VariableTree param, boolean spring) {
            String type = param.getType().toString();
            if (spring) return matches(type, "org.springframework.ai.chat.model.ToolContext");
            return matches(type, "dev.langchain4j.invocation.InvocationContext")
                    || param.getModifiers().getAnnotations().stream().anyMatch(a ->
                    matches(a.getAnnotationType().toString(), LANGCHAIN + "ToolMemoryId"));
        }

        private void add(MethodTree method, VariableTree param, boolean spring) {
            var owner = (unit.getPackageName() == null ? "" : unit.getPackageName() + ".")
                    + String.join("$", owners);
            String prefix = csv(file, line(param == null ? method : param), spring ? "spring-ai" : "langchain4j",
                    owner, method.getName().toString(), line(method));
            if (param == null) {
                rows.add(prefix + ",,,,");
                return;
            }
            boolean nullable = false;
            Map<String, ExpressionTree> values = Map.of();
            for (var annotation : param.getModifiers().getAnnotations()) {
                String name = annotation.getAnnotationType().toString();
                if (name.equals("Nullable") || name.endsWith(".Nullable")) nullable = true;
                if (matches(name, spring ? SPRING + "ToolParam" : LANGCHAIN + "P")) values = attributes(annotation);
            }
            String type = param.getType().toString();
            String required = !values.containsKey("required") ? "implicit"
                    : values.get("required") instanceof LiteralTree literal
                    && literal.getValue() instanceof Boolean flag ? flag.toString() : "unknown";
            if (nullable) required = "nullable";
            if (type.startsWith("Optional<") || type.startsWith("java.util.Optional<")) required = "wrapper";
            if (values.containsKey("defaultValue")) required = "defaulted";
            var description = values.getOrDefault("description", spring ? null : values.get("value"));
            String finding = "";
            if ((required.equals("false") || required.equals("nullable"))
                    && param.getType() instanceof PrimitiveTypeTree) {
                finding = "OPTIONAL_PRIMITIVE";
            } else if ((required.equals("implicit") || required.equals("true"))
                    && description instanceof LiteralTree literal && literal.getValue() instanceof String text
                    && OPTIONAL.matcher(text).find()) {
                finding = "OPTIONAL_TEXT";
            }
            rows.add(prefix + "," + csv(param.getName().toString(), type, required, finding));
        }

        private String line(Tree node) {
            return Long.toString(unit.getLineMap().getLineNumber(positions.getStartPosition(unit, node)));
        }
    }

    private static Map<String, ExpressionTree> attributes(AnnotationTree annotation) {
        var values = new HashMap<String, ExpressionTree>();
        for (var arg : annotation.getArguments()) {
            if (arg instanceof AssignmentTree a) values.put(a.getVariable().toString(), a.getExpression());
            else values.put("value", arg);
        }
        return values;
    }

    private static String csv(String... fields) {
        return java.util.Arrays.stream(fields).map(s -> s.matches("(?s).*[\",\\r\\n].*")
                ? "\"" + s.replace("\"", "\"\"") + "\"" : s).collect(Collectors.joining(","));
    }
}
