/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.tck;

import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.mvel3.Mode;
import org.junit.jupiter.api.BeforeAll;
import org.mvel3.ClassFilter;
import org.mvel3.ClassFilterException;
import org.mvel3.ClassManager;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

class ClassFilterTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    private Evaluator<Map<String, Object>, Void, Object> compile(Mode mode, String expression, ClassFilter filter) {
        return compile(mode, expression, filter, Set.of());
    }

    private Evaluator<Map<String, Object>, Void, Object> compile(Mode mode, String expression, ClassFilter filter, Set<String> imports) {
        MVELBuilder<Map<String, Object>, Void, Object> b = MVEL.<Object>map()
                                                               .<Object>out(Object.class)
                                                               .expression(expression)
                                                               .classManager(new ClassManager())
                                                               .classLoader(ClassLoader.getSystemClassLoader())
                                                               .imports(imports);
        if (filter != null) {
            b.classFilter(filter);
        }
        return b.compile(mode);
    }

    private Evaluator<Map<String, Object>, Void, Object> compileBlock(Mode mode, String block, ClassFilter filter, Set<String> imports) {
        return compileBlock(mode, block, filter, imports, Set.of());
    }

    private Evaluator<Map<String, Object>, Void, Object> compileBlock(Mode mode, String block, ClassFilter filter,
                                                                      Set<String> imports, Set<String> staticImports) {
        MVELBuilder<Map<String, Object>, Void, Object> b = MVEL.<Object>map()
                .<Object>out(Object.class)
                .block(block)
                .classManager(new ClassManager())
                .classLoader(ClassLoader.getSystemClassLoader())
                .imports(imports)
                .staticImports(staticImports);
        if (filter != null) {
            b.classFilter(filter);
        }
        return b.compile(mode);
    }

    // 1. no filter configured → no restriction (regression check)
    @ParameterizedTest
    @EnumSource(Mode.class)
    void noFilter_allowsEverything(Mode mode) {
        assertThatNoException().isThrownBy(() ->
                compile(mode, "new java.util.ArrayList()", null));
    }

    // 2. blocklist rejects Runtime
    @ParameterizedTest
    @EnumSource(Mode.class)
    void blocklist_rejectsRuntime(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "Runtime.getRuntime()", filter))
                .satisfies(ex -> {
                    assertThat(ex.getMessage()).contains("java.lang.Runtime");
                    assertThat(ex.getViolations()).isNotEmpty();
                });
    }

    // 3. blocklistWithSubtypes rejects subtypes
    @ParameterizedTest
    @EnumSource(Mode.class)
    void blocklistWithSubtypes_rejectsSubtype(Mode mode) {
        // URLClassLoader extends ClassLoader -> blocked
        ClassFilter filter = ClassFilter.blocklistWithSubtypes(ClassLoader.class);
        Set<String> imports = new HashSet<>();
        imports.add("java.net.URLClassLoader");
        imports.add("java.net.URL");
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "new URLClassLoader(new URL[0])", filter, imports));
    }

    // 4. allowlist — allowed class works, unlisted class rejected
    @ParameterizedTest
    @EnumSource(Mode.class)
    void allowlist_allowsListedAndRejectsOthers(Mode mode) {
        ClassFilter filter = ClassFilter.allowlist(ArrayList.class, String.class, Object.class);

        assertThatNoException().isThrownBy(() ->
                compile(mode, "new ArrayList()", filter, Set.of("java.util.ArrayList")));

        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "new HashMap()", filter, Set.of("java.util.HashMap")));
    }

    // 5. SAFE_PRESET — normal code works, dangerous code blocked
    @ParameterizedTest
    @EnumSource(Mode.class)
    void safePreset_blocksRuntimeAllowsCollections(Mode mode) {
        Set<String> imports = Set.of("java.util.ArrayList");
        assertThatNoException().isThrownBy(() ->
                compile(mode, "new ArrayList()", ClassFilter.SAFE_PRESET, imports));

        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "Runtime.getRuntime()", ClassFilter.SAFE_PRESET));
    }

    // 6. Import-level rejection. Note: JavaParser silently drops java.lang
    // imports because java.lang is auto-imported, so we test with java.io.File.
    @ParameterizedTest
    @EnumSource(Mode.class)
    void importOfBlockedClass_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(java.io.File.class);
        Set<String> imports = Set.of("java.io.File");
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "1", filter, imports))
                .satisfies(ex -> assertThat(ex.getMessage()).contains("java.io.File"));
    }

    // 7. .class literal rejection
    @ParameterizedTest
    @EnumSource(Mode.class)
    void classLiteral_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "java.lang.Runtime.class", filter));
    }

    // 8. array-of-blocked-type rejection
    @ParameterizedTest
    @EnumSource(Mode.class)
    void arrayOfBlockedClass_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "new java.lang.Runtime[0]", filter));
    }

    // 9. instanceof rejection
    @ParameterizedTest
    @EnumSource(Mode.class)
    void instanceofBlockedClass_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklistWithSubtypes(ClassLoader.class);
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", "hello");
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "x instanceof java.lang.ClassLoader", filter));
    }

    // 10. Batched error output — multiple violations in one exception
    @ParameterizedTest
    @EnumSource(Mode.class)
    void batchedErrors_reportedTogether(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class, java.io.File.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compileBlock(
                        mode, "java.lang.Runtime r = null; java.io.File f = null; return r;",
                        filter, Set.of()))
                .satisfies(ex -> {
                    assertThat(ex.getViolations()).hasSizeGreaterThanOrEqualTo(2);
                    String msg = ex.getMessage();
                    assertThat(msg).contains("Runtime");
                    assertThat(msg).contains("File");
                });
    }

    // 11. Blocklist exact-match does NOT reject subtypes unintentionally
    @ParameterizedTest
    @EnumSource(Mode.class)
    void blocklistExactMatch_doesNotRejectUnrelated(Mode mode) {
        // blocklist Runtime but don't touch Object/ArrayList/etc. Every
        // method call's declaringType() chain passes through Object, so a
        // broken implementation would flag this.
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatNoException().isThrownBy(() ->
                compile(mode, "new java.util.ArrayList().toString()", filter));
    }

    // 12. Exact blocklist does NOT reject Runtime's supertype Object
    @ParameterizedTest
    @EnumSource(Mode.class)
    void blocklistExactMatch_doesNotRejectSupertype(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(ArrayList.class);
        // HashMap uses Object in its method chain; must still compile
        assertThatNoException().isThrownBy(() ->
                compile(mode, "new java.util.HashMap().toString()", filter));
    }

    // 13. blocklistPackage rejects members of the package
    @ParameterizedTest
    @EnumSource(Mode.class)
    void blocklistPackage_rejectsPackageMember(Mode mode) {
        ClassFilter filter = ClassFilter.blocklistPackage("java.lang.reflect.");
        Set<String> imports = Set.of("java.lang.reflect.Method");
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "1", filter, imports));
    }

    // 14. Composed filter: allowlist AND blocklist must BOTH pass
    @ParameterizedTest
    @EnumSource(Mode.class)
    void composedFilter_allowlistAndBlocklist(Mode mode) {
        ClassFilter filter = ClassFilter.allowlistWithSubtypes(Object.class)
                .and(ClassFilter.blocklist(Runtime.class));
        // ArrayList -> accepted by allowlist, not in blocklist -> OK
        Set<String> imports = Set.of("java.util.ArrayList");
        assertThatNoException().isThrownBy(() ->
                compile(mode, "new ArrayList()", filter, imports));
        // Runtime -> accepted by allowlist but in blocklist -> rejected
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "Runtime.getRuntime()", filter));
    }

    // 15. Violations carry source position
    @ParameterizedTest
    @EnumSource(Mode.class)
    void violation_hasSourcePosition(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compile(mode, "Runtime.getRuntime()", filter))
                .satisfies(ex -> {
                    List<ClassFilterException.Violation> vs = ex.getViolations();
                    assertThat(vs).isNotEmpty();
                    assertThat(vs.get(0).line()).isPositive();
                });
    }

    // 16. Normal evaluator execution works end-to-end with filter configured
    @ParameterizedTest
    @EnumSource(Mode.class)
    void endToEnd_evalRunsWithFilter(Mode mode) {
        Evaluator<Map<String, Object>, Void, Object> eval = compile(
                mode, "1 + 2", ClassFilter.SAFE_PRESET);
        assertThat(eval.eval(new HashMap<>())).isEqualTo(3);
    }

    // 17. A blocked class named in a generic type argument is rejected
    @ParameterizedTest
    @EnumSource(Mode.class)
    void typeArgumentOfBlockedClass_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compileBlock(
                        mode, "java.util.List<java.lang.Runtime> l = null; return l;", filter, Set.of()))
                .satisfies(ex -> assertThat(ex.getMessage()).contains("java.lang.Runtime"));
    }

    // 18. Type arguments are checked at every nesting depth
    @ParameterizedTest
    @EnumSource(Mode.class)
    void nestedTypeArgumentOfBlockedClass_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(java.io.File.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compileBlock(
                        mode, "java.util.Map<java.lang.String, java.util.List<java.io.File>> m = null; return m;",
                        filter, Set.of()))
                .satisfies(ex -> assertThat(ex.getMessage()).contains("java.io.File"));
    }

    // 19. Package scope prefixes are still not treated as class references
    @ParameterizedTest
    @EnumSource(Mode.class)
    void packageScopePrefix_notReported(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(Runtime.class);
        assertThatNoException().isThrownBy(() -> compileBlock(
                mode, "java.util.List<java.lang.String> l = null; return l;", filter, Set.of()));
    }

    // 20. A static star import of a blocked class is rejected. Its members
    // are readable unqualified, so no node in the body names the class.
    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticStarImportOfBlockedClass_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(java.io.File.class);
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compileBlock(mode, "return separator;", filter, Set.of(), Set.of("java.io.File.*")))
                .satisfies(ex -> assertThat(ex.getMessage()).contains("java.io.File"));
    }

    // 21. Same for a class caught by a package prefix filter
    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticStarImportOfBlockedPackage_rejected(Mode mode) {
        ClassFilter filter = ClassFilter.blocklistPackage("java.lang.reflect.");
        assertThatExceptionOfType(ClassFilterException.class)
                .isThrownBy(() -> compileBlock(mode, "return 1;", filter, Set.of(), Set.of("java.lang.reflect.Array.*")))
                .satisfies(ex -> assertThat(ex.getMessage()).contains("java.lang.reflect.Array"));
    }

    // 22. A static star import of a permitted class still compiles
    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticStarImportOfAllowedClass_accepted(Mode mode) {
        ClassFilter filter = ClassFilter.blocklist(java.io.File.class);
        assertThatNoException().isThrownBy(() ->
                compileBlock(mode, "return emptyList();", filter, Set.of(), Set.of("java.util.Collections.*")));
    }
}
