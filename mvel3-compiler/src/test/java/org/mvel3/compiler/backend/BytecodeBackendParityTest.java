package org.mvel3.compiler.backend;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.TypeVariable;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BytecodeBackendParityTest {

    @Test
    void mixedConstructProjectProducesSameBehaviorAcrossBackends() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-mixed");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();

        assertThat(bytecodeResult.bytecode().keySet())
                .as("bytecode backend should produce the same classes as javac")
                .containsAll(javacResult.bytecode().keySet());

        verifyBehavior(javacResult.bytecode(), "javac");
        verifyBehavior(bytecodeResult.bytecode(), "bytecode");
    }

    @Test
    void mixedConstructProjectCompilesAllUnitsDirectly() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-mixed");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.stats().direct())
                .as("all 4 units should compile directly — fallback: " + result.stats().fallback()
                        + " diagnostics: " + result.diagnostics())
                .isEqualTo(4);
        assertThat(result.stats().fallback()).isEqualTo(0);
    }

    @Test
    void crossFileITProjectProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("../mvel3-maven-plugin/src/test/resources/projects/cross-file");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(bytecodeResult.hasErrors()).as("bytecode errors").isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyCrossFileBehavior(javacResult.bytecode(), "javac");
        verifyCrossFileBehavior(bytecodeResult.bytecode(), "bytecode");
    }

    @Test
    void previouslyUnsupportedEnumBodiesNowCompileDirectly() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-unsupported");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.stats().direct())
                .as("enum with class bodies should now compile directly — diagnostics: " + result.diagnostics())
                .isEqualTo(1);
        assertThat(result.stats().fallback()).isEqualTo(0);

        Class<?> statusClass = loadClass(result.bytecode(), "com.example.Status");
        assertThat(statusClass.isEnum()).isTrue();
        Object active = statusClass.getDeclaredMethod("valueOf", String.class).invoke(null, "ACTIVE");
        Method label = statusClass.getDeclaredMethod("label");
        assertThat(label.invoke(active)).isEqualTo("Active");
    }

    private void verifyBehavior(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> priorityClass = loader.loadClass("com.example.clinic.Priority");
        Class<?> patientClass = loader.loadClass("com.example.clinic.Patient");
        Class<?> wardClass = loader.loadClass("com.example.clinic.Ward");
        Class<?> treatableClass = loader.loadClass("com.example.clinic.Treatable");

        assertThat(priorityClass.isEnum()).as(backend + ": Priority is enum").isTrue();
        assertThat(treatableClass.isInterface()).as(backend + ": Treatable is interface").isTrue();
        assertThat(treatableClass.isAssignableFrom(patientClass))
                .as(backend + ": Patient implements Treatable").isTrue();

        Object critical = priorityClass.getDeclaredMethod("valueOf", String.class).invoke(null, "CRITICAL");
        Object routine = priorityClass.getDeclaredMethod("valueOf", String.class).invoke(null, "ROUTINE");

        Object p1 = patientClass.getDeclaredConstructor(String.class, String.class, priorityClass)
                .newInstance("Ada", "fracture", critical);
        Object p2 = patientClass.getDeclaredConstructor(String.class, String.class, priorityClass)
                .newInstance("Bob", "headache", routine);

        Method triageLabel = patientClass.getDeclaredMethod("triageLabel");
        assertThat(triageLabel.invoke(p1)).as(backend + ": triageLabel p1")
                .isEqualTo("[CRITICAL] Ada — fracture");
        assertThat(triageLabel.invoke(p2)).as(backend + ": triageLabel p2")
                .isEqualTo("[ROUTINE] Bob — headache");

        Method condition = patientClass.getDeclaredMethod("condition");
        assertThat(condition.invoke(p1)).as(backend + ": condition").isEqualTo("fracture");

        Method severity = patientClass.getDeclaredMethod("severity");
        assertThat(severity.invoke(p1)).as(backend + ": severity CRITICAL").isEqualTo(0);
        assertThat(severity.invoke(p2)).as(backend + ": severity ROUTINE").isEqualTo(2);

        Object ward = wardClass.getDeclaredConstructor(String.class).newInstance("Emergency");
        Object patients = Array.newInstance(patientClass, 2);
        Array.set(patients, 0, p1);
        Array.set(patients, 1, p2);

        Method countCritical = wardClass.getDeclaredMethod("countCritical", patients.getClass());
        assertThat(countCritical.invoke(ward, patients)).as(backend + ": countCritical").isEqualTo(1);

        Method summary = wardClass.getDeclaredMethod("summary", patients.getClass());
        assertThat(summary.invoke(ward, patients)).as(backend + ": summary")
                .isEqualTo("Emergency: 2 patients, 1 critical");
    }

    private void verifyCrossFileBehavior(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> productClass = loader.loadClass("com.example.warehouse.Product");
        Class<?> inventoryClass = loader.loadClass("com.example.warehouse.Inventory");

        Object p1 = productClass.getDeclaredConstructor(String.class, double.class)
                .newInstance("Widget", 9.99);
        Object p2 = productClass.getDeclaredConstructor(String.class, double.class)
                .newInstance("Gadget", 29.99);

        Method label = productClass.getDeclaredMethod("label");
        assertThat(label.invoke(p1)).as(backend + ": label").isEqualTo("Widget ($9.99)");

        Object inventory = inventoryClass.getDeclaredConstructor().newInstance();
        Object products = Array.newInstance(productClass, 2);
        Array.set(products, 0, p1);
        Array.set(products, 1, p2);

        Method countExpensive = inventoryClass.getDeclaredMethod("countExpensive", products.getClass(), double.class);
        assertThat(countExpensive.invoke(inventory, products, 15.0))
                .as(backend + ": countExpensive").isEqualTo(1);
    }

    @Test
    void mvelSugarProjectCompilesDirectlyWithSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("../mvel3-maven-plugin/src/test/resources/projects/mvel-sugar");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors").isFalse();
        assertThat(bytecodeResult.hasErrors())
                .as("bytecode errors: " + bytecodeResult.diagnostics())
                .isFalse();
        assertThat(bytecodeResult.stats().fallback())
                .as("mvel-sugar should compile directly — diagnostics: " + bytecodeResult.diagnostics())
                .isEqualTo(0);

        verifyMvelSugar(javacResult.bytecode(), "javac");
        verifyMvelSugar(bytecodeResult.bytecode(), "bytecode");
    }

    private void verifyMvelSugar(Map<String, byte[]> bytecode, String backend) throws Exception {
        Class<?> helper = loadClass(bytecode, "com.example.recipe.RecipeHelper");
        Object instance = helper.getDeclaredConstructor().newInstance();

        Method totalCalories = helper.getDeclaredMethod("totalCalories", int.class, int.class, int.class);
        assertThat(totalCalories.invoke(instance, 30, 50, 20))
                .as(backend + ": totalCalories").isEqualTo(500);

        Method classify = helper.getDeclaredMethod("classify", int.class);
        assertThat(classify.invoke(instance, 150)).as(backend + ": classify light").isEqualTo("light");
        assertThat(classify.invoke(instance, 350)).as(backend + ": classify moderate").isEqualTo("moderate");
        assertThat(classify.invoke(instance, 600)).as(backend + ": classify heavy").isEqualTo("heavy");

        Method describeServing = helper.getDeclaredMethod("describeServing", String.class, Integer.class);
        assertThat(describeServing.invoke(instance, "Pasta", 4))
                .as(backend + ": describeServing").isEqualTo("Pasta serves 4");
        assertThat(describeServing.invoke(instance, null, null))
                .as(backend + ": describeServing nulls").isEqualTo("unknown dish serves 1");

        Method firstIngredient = helper.getDeclaredMethod("firstIngredient", java.util.List.class);
        assertThat(firstIngredient.invoke(instance, java.util.List.of("flour", "sugar")))
                .as(backend + ": firstIngredient").isEqualTo("flour");
        assertThat(firstIngredient.invoke(instance, (Object) null))
                .as(backend + ": firstIngredient null").isEqualTo("none");
    }


    @Test
    void explicitImportAcrossPackagesProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("crossfile-explicit-import");

        TranspileBackend.Result javacResult    = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result  bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyExplicitImport(javacResult.bytecode(), "javac");
        verifyExplicitImport(bytecodeResult.bytecode(), "bytecode");
    }

    private void verifyExplicitImport(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> gradeClass      = loader.loadClass("com.example.school.grades.LetterGrade");
        Class<?> transcriptClass = loader.loadClass("com.example.school.Transcript");

        Object gradeA = gradeClass.getDeclaredConstructor(String.class, double.class)
                                  .newInstance("A", 4.0);
        Object gradeB = gradeClass.getDeclaredConstructor(String.class, double.class)
                                  .newInstance("B", 3.0);

        Method display = gradeClass.getDeclaredMethod("display");
        assertThat(display.invoke(gradeA)).as(backend + ": display A").isEqualTo("A (4.0)");

        Object transcript = transcriptClass.getDeclaredConstructor(String.class)
                                           .newInstance("Alice");

        Method formatGrade = transcriptClass.getDeclaredMethod("formatGrade", gradeClass);
        assertThat(formatGrade.invoke(transcript, gradeA))
                .as(backend + ": formatGrade").isEqualTo("Alice: A (4.0)");

        Object grades = Array.newInstance(gradeClass, 2);
        Array.set(grades, 0, gradeA);
        Array.set(grades, 1, gradeB);
        Method gpa = transcriptClass.getDeclaredMethod("gpa", grades.getClass());
        assertThat(gpa.invoke(transcript, grades))
                .as(backend + ": gpa").isEqualTo(3.5);
    }

    @Test
    void wildcardImportAcrossPackagesProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("crossfile-wildcard-import");

        TranspileBackend.Result javacResult    = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result  bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyWildcardImport(javacResult.bytecode(), "javac");
        verifyWildcardImport(bytecodeResult.bytecode(), "bytecode");
    }

    private void verifyWildcardImport(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> chickenClass = loader.loadClass("com.example.farm.animals.Chicken");
        Class<?> cowClass     = loader.loadClass("com.example.farm.animals.Cow");
        Class<?> reportClass  = loader.loadClass("com.example.farm.FarmReport");

        Object hen = chickenClass.getDeclaredConstructor(String.class, int.class)
                                 .newInstance("Henrietta", 3);
        Object rooster = chickenClass.getDeclaredConstructor(String.class, int.class)
                                     .newInstance("Rex", 0);

        Method weeklyEggs = chickenClass.getDeclaredMethod("weeklyEggs");
        assertThat(weeklyEggs.invoke(hen)).as(backend + ": weeklyEggs").isEqualTo(21);

        Object daisy = cowClass.getDeclaredConstructor(String.class, double.class)
                               .newInstance("Daisy", 25.0);

        Object chickens = Array.newInstance(chickenClass, 2);
        Array.set(chickens, 0, hen);
        Array.set(chickens, 1, rooster);

        Object cows = Array.newInstance(cowClass, 1);
        Array.set(cows, 0, daisy);

        Object report = reportClass.getDeclaredConstructor(String.class)
                                   .newInstance("Green Acres");

        Method totalWeeklyEggs = reportClass.getDeclaredMethod("totalWeeklyEggs", chickens.getClass());
        assertThat(totalWeeklyEggs.invoke(report, chickens))
                .as(backend + ": totalWeeklyEggs").isEqualTo(21);

        Method summary = reportClass.getDeclaredMethod("summary", chickens.getClass(), cows.getClass());
        assertThat(summary.invoke(report, chickens, cows))
                .as(backend + ": summary").isEqualTo("Green Acres: 2 chickens, 1 cows");
    }

    @Test
    void genericClassCrossFileProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("crossfile-generics");

        TranspileBackend.Result javacResult    = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result  bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyGenericsCrossFile(javacResult.bytecode(), "javac");
        verifyGenericsCrossFile(bytecodeResult.bytecode(), "bytecode");

        Class<?> javacCrate = new MapClassLoader(javacResult.bytecode(), getClass().getClassLoader())
                .loadClass("com.example.logistics.Crate");
        TypeVariable<?>[] typeParams = javacCrate.getTypeParameters();
        assertThat(typeParams).as("javac: Crate has type parameter").hasSize(1);
        assertThat(typeParams[0].getName()).as("javac: type param name").isEqualTo("T");
    }

    private void verifyGenericsCrossFile(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> crateClass     = loader.loadClass("com.example.logistics.Crate");
        Class<?> warehouseClass = loader.loadClass("com.example.logistics.Warehouse");

        Object crate = crateClass.getDeclaredConstructor(Object.class)
                                 .newInstance("Electronics");
        Method label = crateClass.getDeclaredMethod("label");
        assertThat(label.invoke(crate)).as(backend + ": crate label").isEqualTo("Crate: Electronics");
        Method contents = crateClass.getDeclaredMethod("contents");
        assertThat(contents.invoke(crate)).as(backend + ": crate contents").isEqualTo("Electronics");

        Object warehouse = warehouseClass.getDeclaredConstructor(String.class)
                                         .newInstance("Denver");
        Method shipItem = warehouseClass.getDeclaredMethod("shipItem", String.class);
        assertThat(shipItem.invoke(warehouse, "Laptop"))
                .as(backend + ": shipItem").isEqualTo("Denver ships Crate: Laptop");
    }

    @Test
    void interfaceImplementationCrossFileProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("crossfile-interface-impl");

        TranspileBackend.Result javacResult    = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result  bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyInterfaceImpl(javacResult.bytecode(), "javac");
        verifyInterfaceImpl(bytecodeResult.bytecode(), "bytecode");
    }

    private void verifyInterfaceImpl(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> vehicleClass = loader.loadClass("com.example.fleet.Vehicle");
        Class<?> truckClass   = loader.loadClass("com.example.fleet.Truck");

        assertThat(vehicleClass.isInterface()).as(backend + ": Vehicle is interface").isTrue();
        assertThat(vehicleClass.isAssignableFrom(truckClass))
                .as(backend + ": Truck implements Vehicle").isTrue();

        Object truck = truckClass.getDeclaredConstructor(String.class, int.class)
                                 .newInstance("Volvo FH16", 25);

        assertThat(vehicleClass.isInstance(truck))
                .as(backend + ": truck instanceof Vehicle").isTrue();

        Method type = truckClass.getDeclaredMethod("type");
        assertThat(type.invoke(truck)).as(backend + ": type").isEqualTo("truck");

        Method capacity = truckClass.getDeclaredMethod("capacity");
        assertThat(capacity.invoke(truck)).as(backend + ": capacity").isEqualTo(25);

        Method describe = truckClass.getDeclaredMethod("describe");
        assertThat(describe.invoke(truck)).as(backend + ": describe").isEqualTo("Volvo FH16 (25t)");

        Method vehicleDescribe = vehicleClass.getDeclaredMethod("describe");
        assertThat(vehicleDescribe.invoke(truck))
                .as(backend + ": polymorphic dispatch via interface").isEqualTo("Volvo FH16 (25t)");
    }

    @Test
    void enumWithMethodsCrossFileProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("crossfile-enum-methods");

        TranspileBackend.Result javacResult    = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result  bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyEnumMethods(javacResult.bytecode(), "javac");
        verifyEnumMethods(bytecodeResult.bytecode(), "bytecode");
    }

    private void verifyEnumMethods(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> seasonClass   = loader.loadClass("com.example.weather.Season");
        Class<?> forecastClass = loader.loadClass("com.example.weather.Forecast");

        assertThat(seasonClass.isEnum()).as(backend + ": Season is enum").isTrue();

        Object summer = seasonClass.getDeclaredMethod("valueOf", String.class).invoke(null, "SUMMER");
        Object winter = seasonClass.getDeclaredMethod("valueOf", String.class).invoke(null, "WINTER");

        Method isWarm = seasonClass.getDeclaredMethod("isWarm");
        assertThat(isWarm.invoke(summer)).as(backend + ": SUMMER isWarm").isEqualTo(true);
        assertThat(isWarm.invoke(winter)).as(backend + ": WINTER isWarm").isEqualTo(false);

        Method opposite = seasonClass.getDeclaredMethod("opposite");
        assertThat(opposite.invoke(summer)).as(backend + ": SUMMER opposite").isEqualTo("WINTER");
        assertThat(opposite.invoke(winter)).as(backend + ": WINTER opposite").isEqualTo("SUMMER");

        Object forecast = forecastClass.getDeclaredConstructor(seasonClass, int.class)
                                       .newInstance(summer, 32);

        Method summary = forecastClass.getDeclaredMethod("summary");
        assertThat(summary.invoke(forecast))
                .as(backend + ": summer forecast").isEqualTo("SUMMER: 32 degrees (warm)");

        Method oppositeSeason = forecastClass.getDeclaredMethod("oppositeSeason");
        assertThat(oppositeSeason.invoke(forecast))
                .as(backend + ": opposite season").isEqualTo("WINTER");
    }

    @Test
    void circularGenericsCrossFileProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("crossfile-circular-generics");

        TranspileBackend.Result javacResult    = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result  bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyCircularGenerics(javacResult.bytecode(), "javac");
        verifyCircularGenerics(bytecodeResult.bytecode(), "bytecode");

        MapClassLoader javacLoader = new MapClassLoader(javacResult.bytecode(), getClass().getClassLoader());
        Class<?> javacNode = javacLoader.loadClass("com.example.graph.GraphNode");
        Class<?> javacEdge = javacLoader.loadClass("com.example.graph.GraphEdge");

        TypeVariable<?>[] nodeTypeParams = javacNode.getTypeParameters();
        assertThat(nodeTypeParams).as("javac: GraphNode has type parameter").hasSize(1);
        assertThat(nodeTypeParams[0].getName()).as("javac: node type param name").isEqualTo("E");
        assertThat(nodeTypeParams[0].getBounds()[0])
                .as("javac: E bound is GraphEdge").isEqualTo(javacEdge);

        TypeVariable<?>[] edgeTypeParams = javacEdge.getTypeParameters();
        assertThat(edgeTypeParams).as("javac: GraphEdge has type parameter").hasSize(1);
        assertThat(edgeTypeParams[0].getName()).as("javac: edge type param name").isEqualTo("N");
        assertThat(edgeTypeParams[0].getBounds()[0])
                .as("javac: N bound is GraphNode").isEqualTo(javacNode);
    }

    private void verifyCircularGenerics(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> nodeClass = loader.loadClass("com.example.graph.GraphNode");
        Class<?> edgeClass = loader.loadClass("com.example.graph.GraphEdge");

        Object nodeA = nodeClass.getDeclaredConstructor(String.class).newInstance("A");
        Object nodeB = nodeClass.getDeclaredConstructor(String.class).newInstance("B");

        Method nodeName = nodeClass.getDeclaredMethod("name");
        assertThat(nodeName.invoke(nodeA)).as(backend + ": node name").isEqualTo("A");

        Object edge = edgeClass.getDeclaredConstructor(nodeClass, nodeClass)
                               .newInstance(nodeA, nodeB);
        Method edgeLabel = edgeClass.getDeclaredMethod("label");
        assertThat(edgeLabel.invoke(edge)).as(backend + ": edge label").isEqualTo("A -> B");
    }


    @Test
    void annotationPreservationInDirectCompilation() throws Exception {
        ProjectCompilationResult frontEnd = compile("annotation-preservation");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.stats().fallback())
                .as("bytecode compiles directly despite annotations").isEqualTo(0);

        verifyAnnotationBehavior(javacResult.bytecode(), "javac");
        verifyAnnotationBehavior(bytecodeResult.bytecode(), "bytecode");

        verifyJavacAnnotations(javacResult.bytecode());
        verifyBytecodeAnnotationGap(bytecodeResult.bytecode());
    }

    private void verifyAnnotationBehavior(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader      = new MapClassLoader(bytecode, getClass().getClassLoader());
        Class<?>       clinicClass = loader.loadClass("com.example.clinic.AnnotatedClinic");

        Object clinic = clinicClass.getDeclaredConstructor(String.class)
                                   .newInstance("St Mary's");

        Method legacyName = clinicClass.getDeclaredMethod("legacyName");
        assertThat(legacyName.invoke(clinic)).as(backend + ": legacyName").isEqualTo("St Mary's");

        Method currentName = clinicClass.getDeclaredMethod("currentName");
        assertThat(currentName.invoke(clinic)).as(backend + ": currentName").isEqualTo("St Mary's");

        Method toString = clinicClass.getDeclaredMethod("toString");
        assertThat(toString.invoke(clinic)).as(backend + ": toString").isEqualTo("Clinic: St Mary's");

        Method format = clinicClass.getDeclaredMethod("format", String.class);
        assertThat(format.invoke(clinic, "Ward"))
                .as(backend + ": format").isEqualTo("Ward: St Mary's");
    }

    private void verifyJavacAnnotations(Map<String, byte[]> bytecode) throws Exception {
        Class<?> cls = new MapClassLoader(bytecode, getClass().getClassLoader())
                               .loadClass("com.example.clinic.AnnotatedClinic");

        assertThat(cls.isAnnotationPresent(Deprecated.class))
                .as("javac: @Deprecated on class").isTrue();

        Field field = cls.getDeclaredField("name");
        assertThat(field.isAnnotationPresent(Deprecated.class))
                .as("javac: @Deprecated on field").isTrue();

        Method legacy = cls.getDeclaredMethod("legacyName");
        assertThat(legacy.isAnnotationPresent(Deprecated.class))
                .as("javac: @Deprecated on method").isTrue();

        Method current = cls.getDeclaredMethod("currentName");
        assertThat(current.isAnnotationPresent(SuppressWarnings.class))
                .as("javac: @SuppressWarnings is SOURCE retention — not in bytecode").isFalse();

        Method toString = cls.getDeclaredMethod("toString");
        assertThat(toString.isAnnotationPresent(Override.class))
                .as("javac: @Override is SOURCE retention — not in bytecode").isFalse();

        Method format = cls.getDeclaredMethod("format", String.class);
        assertThat(format.getParameterAnnotations()[0])
                .as("javac: @Deprecated on parameter").hasSize(1);
        assertThat(format.getParameterAnnotations()[0][0].annotationType())
                .as("javac: parameter annotation type").isEqualTo(Deprecated.class);
    }

    private void verifyBytecodeAnnotationGap(Map<String, byte[]> bytecode) throws Exception {
        Class<?> cls = new MapClassLoader(bytecode, getClass().getClassLoader())
                               .loadClass("com.example.clinic.AnnotatedClinic");

        assertThat(cls.isAnnotationPresent(Deprecated.class))
                .as("bytecode: @Deprecated on class not preserved (see #773)").isFalse();

        Field field = cls.getDeclaredField("name");
        assertThat(field.isAnnotationPresent(Deprecated.class))
                .as("bytecode: @Deprecated on field not preserved").isFalse();

        Method legacy = cls.getDeclaredMethod("legacyName");
        assertThat(legacy.isAnnotationPresent(Deprecated.class))
                .as("bytecode: @Deprecated on method not preserved").isFalse();

        Method format = cls.getDeclaredMethod("format", String.class);
        assertThat(format.getParameterAnnotations()[0])
                .as("bytecode: @Deprecated on parameter not preserved").isEmpty();
    }


    private Class<?> loadClass(Map<String, byte[]> bytecode, String name) throws Exception {
        return new MapClassLoader(bytecode, getClass().getClassLoader()).loadClass(name);
    }

    private ProjectCompilationResult compile(String projectPath) {
        return MvelProjectCompiler.builder()
                .sourceRoot(Path.of(projectPath.startsWith("..") ? projectPath : "src/test/resources/projects/" + projectPath))
                .build()
                .compile();
    }

    private static class MapClassLoader extends ClassLoader {
        private final Map<String, byte[]> bytecode;

        MapClassLoader(Map<String, byte[]> bytecode, ClassLoader parent) {
            super(parent);
            this.bytecode = bytecode;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = bytecode.get(name);
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            throw new ClassNotFoundException(name);
        }
    }
}
