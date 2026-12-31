package org.nazarius.VovkDataCore.dsl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What the compiler accepts, which is the reason to give fields as getters */
class ConditionTypesTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "gt(User::getAge, 18)",
                "lte(User::getId, 18L)",
                "eq(User::getName, \"Ann\")",
                "like(User::getName, \"A%\")",
                "in(User::getAge, java.util.List.of(1, 2))",
                "gt(User::getBorn, java.time.LocalDate.now())",
                "gt(\"age\", 18)"
            })
    void accepts(String condition) {
        assertTrue(compiles(condition));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "gt(User::getMissing, 18)",
                "gt(User::getAge, \"18\")",
                "lt(User::getName, 18)",
                "gt(User::getBorn, 18)",
                "like(User::getAge, \"1%\")"
            })
    void rejects(String condition) {
        assertFalse(compiles(condition));
    }

    private static boolean compiles(String condition) {
        String source = "import static org.nazarius.VovkDataCore.dsl.Conditions.*;"
                + "class Sample {"
                + "  static class User {"
                + "    Long getId() { return null; }"
                + "    int getAge() { return 0; }"
                + "    String getName() { return null; }"
                + "    java.time.LocalDate getBorn() { return null; }"
                + "  }"
                + "  Object condition() { return " + condition + "; }"
                + "}";
        JavaFileObject file =
                new SimpleJavaFileObject(URI.create("string:///Sample.java"), JavaFileObject.Kind.SOURCE) {
                    @Override
                    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                        return source;
                    }
                };

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        // The last option stops the compiler before it writes class files
        List<String> options = List.of(
                "-proc:none", "-classpath", System.getProperty("java.class.path"), "-XDshould-stop.ifNoError=FLOW");
        return compiler.getTask(null, null, new DiagnosticCollector<>(), options, null, List.of(file))
                .call();
    }
}
