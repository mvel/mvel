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

package org.mvel3.bytecode;

import org.mvel3.CompilerParameters;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELCompilationException;
import org.mvel3.MVELCompiler;
import org.mvel3.lambdaextractor.LambdaRuntime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Compiles and runs one program in a depot, with javac or straight to bytecode, and tells all that can be seen
 * of it: the result and its class, what was thrown, what was written in the logbook, and which variables changed.
 */
final class DepotRun {

    static final String INVALID = "not valid";
    static final String DECLINED = "declined";
    static final String COMPILED = "compiled";

    private static final Set<String> IMPORTS = new LinkedHashSet<>(List.of(
            Depot.class.getCanonicalName(), Depot.Crate.class.getCanonicalName(), Depot.Order.class.getCanonicalName(),
            Depot.Zone.class.getCanonicalName(), Depot.Door.class.getCanonicalName(), Depot.Lorry.class.getCanonicalName(),
            "java.util.*", "java.util.function.*", "java.util.stream.*"));

    private DepotRun() {
    }

    /** The outcome when javac compiles the program. */
    static String withJavac(String program) {
        return run(program, DirectBytecode.Mode.OFF);
    }

    /** The outcome when the program is compiled straight to bytecode, with no javac to fall back on. */
    static String direct(String program) {
        return run(program, DirectBytecode.Mode.REQUIRE);
    }

    /** Whether the program compiles, without running it: {@link #COMPILED}, {@link #INVALID} or why it was declined. */
    static String compiled(String program, DirectBytecode.Mode mode) {
        try {
            compile(program, mode);
            return COMPILED;
        } catch (MVELCompilationException e) {
            return INVALID;
        } catch (UnsupportedConstructException e) {
            return DECLINED + ": " + e.getMessage();
        }
    }

    private static Evaluator<Map<String, Object>, Void, Object> compile(String program, DirectBytecode.Mode mode) {
        DirectBytecode.Mode before = DirectBytecode.mode();
        DirectBytecode.setMode(mode);
        try {
            // A program seen before is otherwise loaded from the class files of the other compiler.
            LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
            return new MVELCompiler().compile(parameters(program));
        } finally {
            DirectBytecode.setMode(before);
        }
    }

    private static String run(String program, DirectBytecode.Mode mode) {
        Evaluator<Map<String, Object>, Void, Object> evaluator;
        try {
            evaluator = compile(program, mode);
        } catch (MVELCompilationException e) {
            return INVALID;
        } catch (UnsupportedConstructException e) {
            return DECLINED + ": " + e.getMessage();
        }
        Depot.gates = 5;
        Depot.logbook();
        Map<String, Object> variables = variables();
        String outcome;
        try {
            outcome = show(evaluator.eval(variables));
        } catch (Exception | AssertionError e) {
            outcome = "throws " + e.getClass().getSimpleName() + (e.getMessage() == null || e instanceof ClassCastException ? "" : " " + e.getMessage())
                      + (e.getSuppressed().length == 0 ? "" : ", suppressed " + e.getSuppressed()[0].getMessage());
        }
        String log = Depot.logbook();
        return outcome + (log.isEmpty() ? "" : " log " + log) + changes(variables);
    }

    private static CompilerParameters<Map<String, Object>, Void, Object> parameters(String program) {
        return MVEL.map().var("skus", List.class, "<String>").var("picked", List.class, "<Integer>").var("onHand", int.class)
                   .var("depot", Depot.class).var("sku", String.class).var("notes", Map.class).var("price", double.class)
                   .var("weight", Long.class)
                   .out(Object.class).block(program).imports(IMPORTS).build();
    }

    private static Map<String, Object> variables() {
        Map<String, Object> variables = new HashMap<>();
        variables.put("skus", new ArrayList<>(List.of("a", "b")));
        variables.put("picked", new ArrayList<>(List.of(1000, 2000)));
        variables.put("onHand", 5);
        variables.put("depot", new Depot());
        variables.put("sku", "str");
        variables.put("notes", new HashMap<>(Map.of("x", "y")));
        variables.put("price", 2.5);
        variables.put("weight", 9L);
        return variables;
    }

    private static String changes(Map<String, Object> after) {
        Map<String, Object> before = variables();
        Map<String, Object> changed = new TreeMap<>();
        after.forEach((name, value) -> {
            if (!name.equals("depot") && !String.valueOf(value).equals(String.valueOf(before.get(name)))) {
                changed.put(name, value);
            }
        });
        return changed.isEmpty() ? "" : " changes " + changed;
    }

    private static String show(Object result) {
        if (result == null) {
            return "null";
        }
        String type = result.getClass().getSimpleName();
        if (result.getClass().isArray()) {
            String text = Arrays.deepToString(new Object[] {result});
            return text.substring(1, text.length() - 1) + " " + type;
        }
        return result + (type.isEmpty() || result instanceof List || result instanceof Map ? "" : " " + type);
    }
}
