package org.mvel3.compiler.backend;

import com.github.javaparser.ast.CompilationUnit;
import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CompanionGeneratorTest {

    @Test
    void generatesInterfaceFromTypeDescriptor() {
        TypeDescriptor td = new TypeDescriptor("com.example.model.Employee", null,
                Map.of(
                        "name", new PropertyDescriptor("name", "java.lang.String",
                                Cardinality.SINGLE, true, true),
                        "salary", new PropertyDescriptor("salary", "java.lang.Double",
                                Cardinality.SINGLE, false, true)
                ), List.of());

        CompanionGenerator gen = new CompanionGenerator();
        CompilationUnit cu = gen.generate(td);

        String source = cu.toString();
        assertThat(source).contains("interface Employee");
        assertThat(source).contains("package com.example.model");
        assertThat(source).contains("String getName()");
        assertThat(source).contains("void setName(String name)");
        assertThat(source).contains("Double getSalary()");
        assertThat(source).contains("void setSalary(Double salary)");
    }

    @Test
    void readOnlyPropertyHasNoSetter() {
        TypeDescriptor td = new TypeDescriptor("com.example.ReadOnly", null,
                Map.of(
                        "id", new PropertyDescriptor("id", "java.lang.Long",
                                Cardinality.SINGLE, true, false)
                ), List.of());

        CompanionGenerator gen = new CompanionGenerator();
        String source = gen.generate(td).toString();

        assertThat(source).contains("Long getId()");
        assertThat(source).doesNotContain("setId");
    }

    @Test
    void listCardinalityGeneratesListType() {
        TypeDescriptor td = new TypeDescriptor("com.example.Order", null,
                Map.of(
                        "items", new PropertyDescriptor("items", "java.lang.String",
                                Cardinality.LIST, false, true)
                ), List.of());

        CompanionGenerator gen = new CompanionGenerator();
        String source = gen.generate(td).toString();

        assertThat(source).contains("java.util.List<String> getItems()");
        assertThat(source).contains("void setItems(java.util.List<String> items)");
    }

    @Test
    void setCardinalityGeneratesSetType() {
        TypeDescriptor td = new TypeDescriptor("com.example.Tags", null,
                Map.of(
                        "values", new PropertyDescriptor("values", "java.lang.String",
                                Cardinality.SET, false, true)
                ), List.of());

        CompanionGenerator gen = new CompanionGenerator();
        String source = gen.generate(td).toString();

        assertThat(source).contains("java.util.Set<String> getValues()");
    }

    @Test
    void mapCardinalityGeneratesMapType() {
        TypeDescriptor td = new TypeDescriptor("com.example.Config", null,
                Map.of(
                        "settings", new PropertyDescriptor("settings", "java.lang.String",
                                Cardinality.MAP, false, true)
                ), List.of());

        CompanionGenerator gen = new CompanionGenerator();
        String source = gen.generate(td).toString();

        assertThat(source).contains("java.util.Map<String, String> getSettings()");
    }

    @Test
    void typeWithSupertypeExtendsIt() {
        TypeDescriptor td = new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of("com.example.Person"));

        CompanionGenerator gen = new CompanionGenerator();
        String source = gen.generate(td).toString();

        assertThat(source).contains("interface Employee extends Person");
    }

    @Test
    void typeWithMultipleSupertypesExtendsAll() {
        TypeDescriptor td = new TypeDescriptor("com.example.Employee", null,
                Map.of(), List.of("com.example.Person", "com.example.Taxable"));

        CompanionGenerator gen = new CompanionGenerator();
        String source = gen.generate(td).toString();

        assertThat(source).contains("interface Employee extends Person, Taxable");
    }

    @Test
    void defaultPackageType() {
        TypeDescriptor td = new TypeDescriptor("SimpleType", null,
                Map.of("value", new PropertyDescriptor("value", "java.lang.Integer",
                        Cardinality.SINGLE, false, true)),
                List.of());

        CompanionGenerator gen = new CompanionGenerator();
        CompilationUnit cu = gen.generate(td);
        String source = cu.toString();

        assertThat(source).contains("interface SimpleType");
        assertThat(source).contains("Integer getValue()");
        assertThat(cu.getPackageDeclaration()).isEmpty();
    }
}
