package org.mvel3.compiler.typesolver;

import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MvelSourceTypeSolverTest {

    @Test
    void resolvesTypeFromRegisteredSignature() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("PayrollService");
        decl.addMethod("calculateBonus", Modifier.Keyword.PUBLIC)
                .setType("double");
        solver.registerSignature("com.example.service.PayrollService", decl);

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.service.PayrollService");

        assertThat(ref.isSolved()).isTrue();
        assertThat(ref.getCorrespondingDeclaration().getQualifiedName())
                .isEqualTo("com.example.service.PayrollService");
    }

    @Test
    void returnsUnsolvedForUnregisteredType() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        SymbolReference<ResolvedReferenceTypeDeclaration> ref =
                solver.tryToSolveType("com.example.Unknown");

        assertThat(ref.isSolved()).isFalse();
    }

    @Test
    void resolvedTypeHasCorrectNameAndPackage() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("EmployeeService");
        solver.registerSignature("com.example.hr.EmployeeService", decl);

        ResolvedReferenceTypeDeclaration resolved =
                solver.tryToSolveType("com.example.hr.EmployeeService").getCorrespondingDeclaration();

        assertThat(resolved.getName()).isEqualTo("EmployeeService");
        assertThat(resolved.getPackageName()).isEqualTo("com.example.hr");
        assertThat(resolved.getClassName()).isEqualTo("EmployeeService");
    }

    @Test
    void resolvedTypeIsClass() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("Calculator");
        solver.registerSignature("com.example.Calculator", decl);

        ResolvedReferenceTypeDeclaration resolved =
                solver.tryToSolveType("com.example.Calculator").getCorrespondingDeclaration();

        assertThat(resolved.isClass()).isTrue();
        assertThat(resolved.isInterface()).isFalse();
    }

    @Test
    void resolvedInterfaceTypeIsInterface() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("Printable");
        decl.setInterface(true);
        solver.registerSignature("com.example.Printable", decl);

        ResolvedReferenceTypeDeclaration resolved =
                solver.tryToSolveType("com.example.Printable").getCorrespondingDeclaration();

        assertThat(resolved.isInterface()).isTrue();
        assertThat(resolved.isClass()).isFalse();
    }

    @Test
    void resolvedTypeHasDeclaredMethodsFromDeclaration() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("Calculator");
        decl.addMethod("add", Modifier.Keyword.PUBLIC)
                .setType("int")
                .addParameter("int", "a")
                .addParameter("int", "b");
        decl.addMethod("subtract", Modifier.Keyword.PUBLIC)
                .setType("int")
                .addParameter("int", "a")
                .addParameter("int", "b");
        solver.registerSignature("com.example.Calculator", decl);

        ResolvedReferenceTypeDeclaration resolved =
                solver.tryToSolveType("com.example.Calculator").getCorrespondingDeclaration();

        Set<ResolvedMethodDeclaration> methods = resolved.getDeclaredMethods();
        var methodNames = methods.stream().map(ResolvedMethodDeclaration::getName).toList();
        assertThat(methodNames).containsExactlyInAnyOrder("add", "subtract");
    }

    @Test
    void resolvedTypeHasFieldsFromDeclaration() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("Employee");
        decl.addField("String", "name", Modifier.Keyword.PRIVATE);
        decl.addField("int", "age", Modifier.Keyword.PRIVATE);
        solver.registerSignature("com.example.Employee", decl);

        ResolvedReferenceTypeDeclaration resolved =
                solver.tryToSolveType("com.example.Employee").getCorrespondingDeclaration();

        assertThat(resolved.hasField("name")).isTrue();
        assertThat(resolved.hasField("age")).isTrue();
        assertThat(resolved.hasField("missing")).isFalse();
    }

    @Test
    void multipleTypesCanBeRegisteredAndResolved() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl1 = new ClassOrInterfaceDeclaration();
        decl1.setName("ServiceA");
        solver.registerSignature("com.example.ServiceA", decl1);

        ClassOrInterfaceDeclaration decl2 = new ClassOrInterfaceDeclaration();
        decl2.setName("ServiceB");
        solver.registerSignature("com.example.ServiceB", decl2);

        assertThat(solver.tryToSolveType("com.example.ServiceA").isSolved()).isTrue();
        assertThat(solver.tryToSolveType("com.example.ServiceB").isSolved()).isTrue();
        assertThat(solver.tryToSolveType("com.example.ServiceC").isSolved()).isFalse();
    }

    @Test
    void laterRegistrationOverwritesPrevious() {
        MvelSourceTypeSolver solver = new MvelSourceTypeSolver();

        ClassOrInterfaceDeclaration decl1 = new ClassOrInterfaceDeclaration();
        decl1.setName("Service");
        solver.registerSignature("com.example.Service", decl1);

        ClassOrInterfaceDeclaration decl2 = new ClassOrInterfaceDeclaration();
        decl2.setName("Service");
        decl2.addMethod("newMethod", Modifier.Keyword.PUBLIC).setType("void");
        solver.registerSignature("com.example.Service", decl2);

        ResolvedReferenceTypeDeclaration resolved =
                solver.tryToSolveType("com.example.Service").getCorrespondingDeclaration();
        var methodNames = resolved.getDeclaredMethods().stream()
                .map(ResolvedMethodDeclaration::getName).toList();
        assertThat(methodNames).contains("newMethod");
    }

    @Test
    void tracksFileMappingForRegisteredTypes() {
        MvelSourceTypeSolver solver       = new MvelSourceTypeSolver();
        Path                 employeeFile = Path.of("com/example/Employee.mvel");

        ClassOrInterfaceDeclaration decl = new ClassOrInterfaceDeclaration();
        decl.setName("Employee");
        solver.registerSignature("com.example.Employee", decl);
        solver.registerFileMapping("com.example.Employee", employeeFile);

        assertThat(solver.getFileForType("com.example.Employee")).hasValue(employeeFile);
        assertThat(solver.getFileForType("com.example.Unknown")).isEmpty();
    }

}
