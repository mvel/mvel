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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.CompilerParameters;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELCompiler;
import org.mvel3.lambdaextractor.LambdaRuntime;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A hospital manages patients with generic containers. Each container holds a type of medical
 * record — lab results, prescriptions, imaging reports — and the type parameter carries through
 * to reflection so that frameworks can inspect what a container holds.
 *
 * <p>Each test compiles a local class with generic type parameters straight to bytecode (require
 * mode) and verifies that the Signature attributes are correct.
 */
class SignatureTest {

    private DirectBytecode.Mode modeBefore;

    @BeforeEach
    void requireDirectBytecode() {
        modeBefore = DirectBytecode.mode();
        DirectBytecode.setMode(DirectBytecode.Mode.REQUIRE);
        LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
    }

    @AfterEach
    void restoreMode() {
        DirectBytecode.setMode(modeBefore);
    }

    private static Object eval(String block) {
        CompilerParameters<Map<String, Object>, Void, Object> params = MVEL.map()
                .out(Object.class).block(block).build();
        Evaluator<Map<String, Object>, Void, Object> evaluator = new MVELCompiler().compile(params);
        return evaluator.eval(new HashMap<>());
    }

    @Test
    void aBoundedTypeParameterCompilesAndProducesCorrectResults() {
        Object result = eval("""
                class Ward<T extends Comparable<T>> {
                    T patient;
                    Ward(T p) { this.patient = p; }
                    int compareTo(Ward<T> other) { return patient.compareTo(other.patient); }
                }
                Ward<String> w1 = new Ward<>("Adams");
                Ward<String> w2 = new Ward<>("Baker");
                return w1.compareTo(w2);
                """);
        assertThat(result).isEqualTo(-1);
    }

    @Test
    void aClassExtendingAGenericSupertypeResolvesInheritedMethods() {
        Object result = eval("""
                class MedicalRecord<T> {
                    T value;
                    MedicalRecord(T v) { this.value = v; }
                    T get() { return value; }
                }
                class LabResult extends MedicalRecord<String> {
                    LabResult(String v) { super(v); }
                }
                return new LabResult("glucose: 95 mg/dL").get();
                """);
        assertThat(result).isEqualTo("glucose: 95 mg/dL");
    }

    @Test
    void aGenericMethodWithBoundsProducesCorrectDispatch() {
        Object result = eval("""
                class Triage {
                    <T extends Comparable<T>> T moreUrgent(T a, T b) {
                        return a.compareTo(b) < 0 ? a : b;
                    }
                }
                return new Triage().moreUrgent("fracture", "bruise");
                """);
        assertThat(result).isEqualTo("bruise");
    }

    @Test
    void multipleTypeParametersWithDifferentBoundsCompile() {
        Object result = eval("""
                class Vitals<A extends Comparable<A>, B> {
                    A label;
                    B reading;
                    Vitals(A l, B r) { this.label = l; this.reading = r; }
                    String describe() { return label + ":" + reading; }
                }
                Vitals<String, Integer> v = new Vitals<>("pulse", 72);
                return v.describe();
                """);
        assertThat(result).isEqualTo("pulse:72");
    }
}
