package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.typesolver.MvelSourceTypeSolver;
import org.mvel3.compiler.typesolver.MvelTypeSolver;
import org.mvel3.trait.MetaModel;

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
                Path.of("src/test/resources/projects/simple/com/example/service/PayrollService.mvel"))).units();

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
                Path.of("src/test/resources/projects/circular/com/example/ServiceB.mvel"))).units();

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
        TwoPassCompiler.Result result = compiler.compile(List.of(
                Path.of("src/test/resources/projects/error/com/example/Good.mvel"),
                Path.of("src/test/resources/projects/error/com/example/Bad.mvel")));

        assertThat(result.units()).hasSizeGreaterThanOrEqualTo(1);
        assertThat(result.units().stream().anyMatch(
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
        TwoPassCompiler.Result result = compiler.compile(List.of());

        assertThat(result.units()).isEmpty();
    }
// Test cases for #787 file-level dependency graph:
// 1. crossFileReferenceTrackedAsMvelSourceDep — correctness  [x]
// 2. circularReferencesProduceBidirectionalDeps — correctness  [x]
// 3. selfContainedFileHasNoMvelSourceDeps — boundary (no deps)  [x]
// 4. fileMappingsRegisteredDuringPass1 — correctness  [x]
// 5. dependencyGraphMapsFilesToFiles — integration  [x]

    @Test
    void crossFileReferenceTrackedAsMvelSourceDep() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel"),
                Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel"))).units();

        MvelCompilationUnit warehouse = units.stream()
                                             .filter(u -> u.mvelFile().toString().endsWith("Warehouse.mvel"))
                                             .findFirst().orElseThrow();

        assertThat(warehouse.referencedMvelSourceTypes())
                .contains("com.example.StockReport");
    }

    @Test
    void circularReferencesProduceBidirectionalDeps() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/circular/com/example/ServiceA.mvel"),
                Path.of("src/test/resources/projects/circular/com/example/ServiceB.mvel"))).units();

        MvelCompilationUnit serviceA = units.stream()
                                            .filter(u -> u.mvelFile().toString().endsWith("ServiceA.mvel"))
                                            .findFirst().orElseThrow();
        MvelCompilationUnit serviceB = units.stream()
                                            .filter(u -> u.mvelFile().toString().endsWith("ServiceB.mvel"))
                                            .findFirst().orElseThrow();

        assertThat(serviceA.referencedMvelSourceTypes())
                .contains("com.example.ServiceB");
        assertThat(serviceB.referencedMvelSourceTypes())
                .contains("com.example.ServiceA");
    }

    @Test
    void selfContainedFileHasNoMvelSourceDeps() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/simple/com/example/service/PayrollService.mvel"))).units();

        assertThat(units.get(0).referencedMvelSourceTypes()).isEmpty();
    }

    @Test
    void fileMappingsRegisteredDuringPass1() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        Path serviceAFile = Path.of("src/test/resources/projects/circular/com/example/ServiceA.mvel");
        Path serviceBFile = Path.of("src/test/resources/projects/circular/com/example/ServiceB.mvel");

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        compiler.compile(List.of(serviceAFile, serviceBFile));

        assertThat(mvelSources.getFileForType("com.example.ServiceA"))
                .hasValue(serviceAFile);
        assertThat(mvelSources.getFileForType("com.example.ServiceB"))
                .hasValue(serviceBFile);
    }

    @Test
    void dependencyGraphMapsFilesToFiles() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        Path warehouseFile   = Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel");
        Path stockReportFile = Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel");

        TwoPassCompiler           compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units    = compiler.compile(List.of(warehouseFile, stockReportFile)).units();

        Map<Path, Set<Path>> graph = TwoPassCompiler.buildFileDependencyGraph(units, mvelSources);

        // Warehouse references StockReport -> edge from Warehouse to StockReport
        assertThat(graph.get(warehouseFile)).contains(stockReportFile);
        // StockReport is self-contained -> no outgoing edges
        assertThat(graph.getOrDefault(stockReportFile, Set.of())).doesNotContain(warehouseFile);
    }

    @Test
    void crossPackageExplicitImportTrackedAsDep() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/crossfile-explicit-import/com/example/school/Transcript.mvel"),
                Path.of("src/test/resources/projects/crossfile-explicit-import/com/example/school/grades/LetterGrade.mvel"))).units();

        MvelCompilationUnit transcript = units.stream()
                                              .filter(u -> u.mvelFile().toString().endsWith("Transcript.mvel"))
                                              .findFirst().orElseThrow();

        assertThat(transcript.referencedMvelSourceTypes())
                .contains("com.example.school.grades.LetterGrade");
    }

    @Test
    void crossPackageWildcardImportTrackedAsDep() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/crossfile-wildcard-import/com/example/farm/FarmReport.mvel"),
                Path.of("src/test/resources/projects/crossfile-wildcard-import/com/example/farm/animals/Chicken.mvel"),
                Path.of("src/test/resources/projects/crossfile-wildcard-import/com/example/farm/animals/Cow.mvel"))).units();

        MvelCompilationUnit farmReport = units.stream()
                                              .filter(u -> u.mvelFile().toString().endsWith("FarmReport.mvel"))
                                              .findFirst().orElseThrow();

        assertThat(farmReport.referencedMvelSourceTypes())
                .containsAll(Set.of("com.example.farm.animals.Chicken", "com.example.farm.animals.Cow"));
    }

    @Test
    void abiHashComputedDuringCompilation() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel"),
                Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel"))).units();

        for (MvelCompilationUnit unit : units) {
            assertThat(unit.abiHash())
                    .as("ABI hash for " + unit.mvelFile().getFileName())
                    .isNotBlank()
                    .hasSize(64);
        }
    }

    @Test
    void abiHashDiffersBetweenDifferentFiles() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compile(List.of(
                Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel"),
                Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel"))).units();

        assertThat(units.get(0).abiHash())
                .isNotEqualTo(units.get(1).abiHash());
    }
// Test cases for #791 incremental TwoPassCompiler:
// 1. incrementalCompilesOnlyDirtyFiles — correctness  [ ]
// 2. incrementalResolvesTypesFromCleanFiles — cross-file  [ ]
// 3. incrementalWithAllDirtyMatchesFullCompile — equivalence  [ ]

    @Test
    void incrementalCompilesOnlyDirtyFiles() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        Path warehouseFile   = Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel");
        Path stockReportFile = Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel");

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        List<MvelCompilationUnit> units = compiler.compileIncremental(
                List.of(warehouseFile, stockReportFile),
                Set.of(warehouseFile)).units();

        assertThat(units).hasSize(1);
        assertThat(units.get(0).mvelFile()).isEqualTo(warehouseFile);
    }

    @Test
    void incrementalResolvesTypesFromCleanFiles() {
        MetaModel            metaModel   = new MetaModel();
        MvelSourceTypeSolver mvelSources = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver = new MvelTypeSolver(metaModel, mvelSources,
                                                       getClass().getClassLoader());

        Path warehouseFile   = Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel");
        Path stockReportFile = Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel");

        TwoPassCompiler compiler = new TwoPassCompiler(typeSolver, mvelSources);
        // Only Warehouse is dirty, but it references StockReport (clean)
        List<MvelCompilationUnit> units = compiler.compileIncremental(
                List.of(warehouseFile, stockReportFile),
                Set.of(warehouseFile)).units();

        assertThat(units).hasSize(1);
        // Warehouse should still resolve its dep on StockReport
        assertThat(units.get(0).referencedMvelSourceTypes())
                .contains("com.example.StockReport");
    }

    @Test
    void incrementalWithAllDirtyMatchesFullCompile() {
        Path       warehouseFile   = Path.of("src/test/resources/projects/crossfile/com/example/Warehouse.mvel");
        Path       stockReportFile = Path.of("src/test/resources/projects/crossfile/com/example/StockReport.mvel");
        List<Path> allFiles        = List.of(warehouseFile, stockReportFile);

        // Full compile
        MetaModel            metaModel1   = new MetaModel();
        MvelSourceTypeSolver mvelSources1 = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver1 = new MvelTypeSolver(metaModel1, mvelSources1,
                                                        getClass().getClassLoader());
        List<MvelCompilationUnit> fullUnits = new TwoPassCompiler(typeSolver1, mvelSources1)
                                                      .compile(allFiles).units();

        // Incremental with all dirty
        MetaModel            metaModel2   = new MetaModel();
        MvelSourceTypeSolver mvelSources2 = new MvelSourceTypeSolver();
        MvelTypeSolver typeSolver2 = new MvelTypeSolver(metaModel2, mvelSources2,
                                                        getClass().getClassLoader());
        List<MvelCompilationUnit> incrUnits = new TwoPassCompiler(typeSolver2, mvelSources2)
                                                      .compileIncremental(allFiles, Set.copyOf(allFiles)).units();

        assertThat(incrUnits).hasSameSizeAs(fullUnits);
        for (int i = 0; i < fullUnits.size(); i++) {
            assertThat(incrUnits.get(i).mvelFile()).isEqualTo(fullUnits.get(i).mvelFile());
            assertThat(incrUnits.get(i).abiHash()).isEqualTo(fullUnits.get(i).abiHash());
            assertThat(incrUnits.get(i).referencedMvelSourceTypes())
                    .isEqualTo(fullUnits.get(i).referencedMvelSourceTypes());
        }
    }


}
