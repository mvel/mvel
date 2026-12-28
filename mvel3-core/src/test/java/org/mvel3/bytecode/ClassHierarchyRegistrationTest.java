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

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A hospital has wards, departments, and equipment — each registered as a class that other classes
 * extend or implement. The hierarchy must resolve cross-references between classes not yet loaded.
 */
class ClassHierarchyRegistrationTest {

    @Test
    void aRegisteredClassIsResolvedAsSubtypeOfItsRegisteredSuperclass() {
        ClassHierarchy h = new ClassHierarchy(getClass().getClassLoader());
        h.registerUnit("hospital/Ward", new ClassHierarchy.ClassInfo(0, "java/lang/Object", List.of(), null));
        h.registerUnit("hospital/EmergencyWard", new ClassHierarchy.ClassInfo(0, "hospital/Ward", List.of(), null));

        assertThat(h.isSubtype("hospital/EmergencyWard", "hospital/Ward")).isTrue();
        assertThat(h.isSubtype("hospital/EmergencyWard", "java/lang/Object")).isTrue();
        assertThat(h.isSubtype("hospital/Ward", "hospital/EmergencyWard")).isFalse();
    }

    @Test
    void aRegisteredInterfaceIsResolvedViaSuperInterfaceChain() {
        ClassHierarchy h = new ClassHierarchy(getClass().getClassLoader());
        h.registerUnit("hospital/Treatable", new ClassHierarchy.ClassInfo(
                org.objectweb.asm.Opcodes.ACC_INTERFACE, "java/lang/Object", List.of(), null));
        h.registerUnit("hospital/Patient", new ClassHierarchy.ClassInfo(
                0, "java/lang/Object", List.of("hospital/Treatable"), null));

        assertThat(h.isSubtype("hospital/Patient", "hospital/Treatable")).isTrue();
        assertThat(h.isInterface("hospital/Treatable")).isTrue();
        assertThat(h.isInterface("hospital/Patient")).isFalse();
    }

    @Test
    void commonSuperClassWorksForTwoRegisteredClasses() {
        ClassHierarchy h = new ClassHierarchy(getClass().getClassLoader());
        h.registerUnit("hospital/Ward", new ClassHierarchy.ClassInfo(0, "java/lang/Object", List.of(), null));
        h.registerUnit("hospital/EmergencyWard", new ClassHierarchy.ClassInfo(0, "hospital/Ward", List.of(), null));
        h.registerUnit("hospital/MaternityWard", new ClassHierarchy.ClassInfo(0, "hospital/Ward", List.of(), null));

        assertThat(h.commonSuperClass("hospital/EmergencyWard", "hospital/MaternityWard")).isEqualTo("hospital/Ward");
    }

    @Test
    void aRegisteredClassShadowsAClassloaderClassOfTheSameName() {
        ClassHierarchy h = new ClassHierarchy(getClass().getClassLoader());
        h.registerUnit("java/util/HashMap", new ClassHierarchy.ClassInfo(0, "java/lang/Object", List.of(), null));

        assertThat(h.isSubtype("java/util/HashMap", "java/util/AbstractMap")).isFalse();
        assertThat(h.isSubtype("java/util/HashMap", "java/lang/Object")).isTrue();
    }

    @Test
    void subtypeCheckThroughRegisteredInterfaceHierarchy() {
        ClassHierarchy h = new ClassHierarchy(getClass().getClassLoader());
        h.registerUnit("hospital/Diagnosable", new ClassHierarchy.ClassInfo(
                org.objectweb.asm.Opcodes.ACC_INTERFACE, "java/lang/Object", List.of(), null));
        h.registerUnit("hospital/Treatable", new ClassHierarchy.ClassInfo(
                org.objectweb.asm.Opcodes.ACC_INTERFACE, "java/lang/Object", List.of("hospital/Diagnosable"), null));
        h.registerUnit("hospital/Patient", new ClassHierarchy.ClassInfo(
                0, "java/lang/Object", List.of("hospital/Treatable"), null));

        assertThat(h.isSubtype("hospital/Patient", "hospital/Diagnosable")).isTrue();
    }

    @Test
    void registrationOrderDoesNotAffectSubtypeChecks() {
        ClassHierarchy h = new ClassHierarchy(getClass().getClassLoader());
        h.registerUnit("hospital/EmergencyWard", new ClassHierarchy.ClassInfo(0, "hospital/Ward", List.of(), null));
        h.registerUnit("hospital/Ward", new ClassHierarchy.ClassInfo(0, "java/lang/Object", List.of(), null));

        assertThat(h.isSubtype("hospital/EmergencyWard", "hospital/Ward")).isTrue();
        assertThat(h.isSubtype("hospital/EmergencyWard", "java/lang/Object")).isTrue();
    }
}
