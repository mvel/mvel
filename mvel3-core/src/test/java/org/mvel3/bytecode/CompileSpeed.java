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

import org.mvel3.ClassManager;
import org.mvel3.CompilerParameters;
import org.mvel3.MVELBatchCompiler;
import org.mvel3.MVELCompiler;
import org.mvel3.lambdaextractor.LambdaRuntime;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Not a test: measures how long it takes to compile the programs of {@code same-as-javac.txt} from source to a
 * loaded class. Run it once for each mode, each in a JVM of its own and with logging off:
 * <pre>
 * java -Dmvel3.bytecode=off    ... org.mvel3.bytecode.CompileSpeed
 * java -Dmvel3.bytecode=prefer ... org.mvel3.bytecode.CompileSpeed
 * </pre>
 */
public final class CompileSpeed {

    private static final int WARM_UP = 5;
    private static final int MEASURED = 5;

    public static void main(String[] args) {
        List<String> programs = SameAsJavacTest.sameAsJavac().map(a -> (String) a.get()[0]).collect(Collectors.toList());
        double first = milliseconds(CompileSpeed::compile, programs.get(0));
        double cold = programs.stream().mapToDouble(p -> milliseconds(CompileSpeed::compile, p)).average().orElseThrow();
        for (int i = 1; i < WARM_UP; i++) {
            programs.forEach(p -> milliseconds(CompileSpeed::compile, p));
        }
        double[] all = medians(programs, CompileSpeed::compile);
        double[] front = medians(programs, p -> new MVELCompiler().transpileToCompilationUnit(p));

        double[] batches = new double[MEASURED];
        for (int round = 0; round < MEASURED; round++) {
            batches[round] = batch(programs);
        }
        Arrays.sort(batches);

        System.out.printf("%s, %d programs, milliseconds for each%n", DirectBytecode.mode(), programs.size());
        System.out.printf("the first in this JVM     %8.1f%n", first);
        System.out.printf("all of them once          %8.1f%n", cold);
        System.out.printf("warm, mean                %8.1f%n", Arrays.stream(all).average().orElseThrow());
        System.out.printf("warm, nine of ten below   %8.1f%n", all[all.length * 9 / 10]);
        System.out.printf("parsing and rewriting     %8.1f%n", Arrays.stream(front).average().orElseThrow());
        System.out.printf("warm, all in one batch    %8.1f%n", batches[MEASURED / 2] / programs.size());
    }

    /** How long it takes to compile all programs with one {@link MVELBatchCompiler}. */
    private static double batch(List<String> programs) {
        LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
        List<CompilerParameters<Map<String, Object>, Void, Object>> parameters = programs.stream().map(DepotRun::parameters).collect(Collectors.toList());
        long start = System.nanoTime();
        MVELBatchCompiler batch = new MVELBatchCompiler(new ClassManager());
        parameters.forEach(batch::add);
        batch.compile(CompileSpeed.class.getClassLoader());
        return (System.nanoTime() - start) / 1e6;
    }

    private static void compile(CompilerParameters<Map<String, Object>, Void, Object> program) {
        new MVELCompiler().compile(program);
    }

    /** The median time of each program, sorted. */
    private static double[] medians(List<String> programs, Consumer<CompilerParameters<Map<String, Object>, Void, Object>> work) {
        double[][] times = new double[programs.size()][MEASURED];
        for (int round = 0; round < MEASURED; round++) {
            for (int i = 0; i < programs.size(); i++) {
                times[i][round] = milliseconds(work, programs.get(i));
            }
        }
        return Arrays.stream(times).mapToDouble(t -> Arrays.stream(t).sorted().toArray()[MEASURED / 2]).sorted().toArray();
    }

    private static double milliseconds(Consumer<CompilerParameters<Map<String, Object>, Void, Object>> work, String program) {
        LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles(); // or it would be loaded from there
        CompilerParameters<Map<String, Object>, Void, Object> parameters = DepotRun.parameters(program);
        long start = System.nanoTime();
        work.accept(parameters);
        return (System.nanoTime() - start) / 1e6;
    }
}
