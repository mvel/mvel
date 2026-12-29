package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TwoPassCompilerTest {

    @Test
    void compilesSingleMvelFile() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/simple/com/example/service/PayrollService.mvel")));

        assertThat(units).hasSize(1);
        assertThat(units.get(0).packageName()).isEqualTo("com.example.service");
        assertThat(units.get(0).ast()).isNotNull();
        assertThat(units.get(0).mvelFile().toString()).endsWith("PayrollService.mvel");
    }

    @Test
    void twoPassResolvesCircularReferences() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/circular/com/example/ServiceA.mvel"),
                Path.of("src/test/resources/projects/circular/com/example/ServiceB.mvel")));

        assertThat(units).hasSize(2);
        var packageNames = units.stream().map(MvelCompilationUnit::packageName).toList();
        assertThat(packageNames).containsOnly("com.example");
    }

    @Test
    void parseErrorInOneFileDoesNotBlockOthers() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/error/com/example/Good.mvel"),
                Path.of("src/test/resources/projects/error/com/example/Bad.mvel")));

        assertThat(units).hasSizeGreaterThanOrEqualTo(1);
        assertThat(units.stream().anyMatch(
                u -> u.mvelFile().toString().endsWith("Good.mvel"))).isTrue();
    }

    @Test
    void pass1RegistersTypesInMvelSourceSolver() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        compiler.compile(List.of(
                Path.of("src/test/resources/projects/circular/com/example/ServiceA.mvel"),
                Path.of("src/test/resources/projects/circular/com/example/ServiceB.mvel")));

        assertThat(mvelSources.tryToSolveType("com.example.ServiceA").isSolved()).isTrue();
        assertThat(mvelSources.tryToSolveType("com.example.ServiceB").isSolved()).isTrue();
    }

    @Test
    void emptyFileListProducesNoUnits() {
        MetaModel metaModel = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of());

        assertThat(units).isEmpty();
    }

    @Test
    void resolvesSchemaTypeReferencedThroughSingleTypeImport() {
        assertThat(referencedSchemaTypes("import com.example.model.Employee;"))
                .containsExactly("com.example.model.Employee");
    }

    @Test
    void resolvesSchemaTypeReferencedThroughOnDemandImport() {
        assertThat(referencedSchemaTypes("import com.example.model.*;"))
                .containsExactly("com.example.model.Employee");
    }

    @Test
    void resolvesSchemaTypeFromTheSamePackage() {
        assertThat(referencedSchemaTypes("", "com.example.model"))
                .containsExactly("com.example.model.Employee");
    }

    @Test
    void singleTypeImportShadowsSchemaTypeFromTheSamePackage() {
        assertThat(referencedSchemaTypes("import org.other.Employee;", "com.example.model"))
                .isEmpty();
    }

    @TempDir
    Path tempDir;

    private Set<String> referencedSchemaTypes(String imports) {
        return referencedSchemaTypes(imports, "com.example.service");
    }

    private Set<String> referencedSchemaTypes(String imports, String packageName) {
        MetaModel metaModel = new MetaModel();
        metaModel.register(new TypeDescriptor("com.example.model.Employee", null,
                Map.of(), List.of()));
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                getClass().getClassLoader());

        Path file = tempDir.resolve("Payroll.mvel");
        try {
            Files.writeString(file, "package " + packageName + ";\n" + imports + "\n"
                    + "class Payroll { void pay(Employee emp) { } }\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        List<MvelCompilationUnit> units = new TwoPassCompiler(typeSolver, mvelSources)
                .compile(List.of(file));
        assertThat(units).hasSize(1);
        return units.get(0).referencedSchemaTypes();
    }
}
