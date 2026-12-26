package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.Mode;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.CoreDynamicProxied;
import org.mvel3.trait.InterfaceSchemaAdapter;
import org.mvel3.trait.MapDataAccessor;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.ReflectiveDataAccessor;
import org.mvel3.trait.TraitPropertyException;
import org.mvel3.trait.TraitProxied;
import org.mvel3.trait.TraitProxy;
import org.mvel3.trait.TypeDescriptor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TraitTest {

    public interface Pet { String name(); String species(); int age(); }
    public interface Owner { String getName(); String getPhone(); void setPhone(String phone); }
    public interface Visit { Pet pet(); Owner owner(); String reason(); boolean emergency(); }
    public interface Diagnosis { String condition(); String treatment(); double cost(); }
    public interface CaseFile { Visit visit(); Diagnosis diagnosis(); String veterinarian(); }
    public interface PetSummary { String name(); int age(); }
    public interface BillingView { String veterinarian(); Diagnosis diagnosis(); }
    public interface MicrochipRecord { String chipId(); }
    public interface Animal { String species(); int legs(); }
    public interface ClinicalPatient { String getName(); String getSpecies(); int getAge(); String getCondition(); String getTreatment(); double getCost(); }
    public interface ClinicOwner { String getOwnerName(); String getPhone(); }
    public interface DetailedPatient { String getName(); String getSpecies(); int getAge(); String getCondition(); ClinicOwner getOwner(); }
    public static class AnimalRecord {
        private final String name; private final String species; private final int age;
        public AnimalRecord(String name, String species, int age) { this.name = name; this.species = species; this.age = age; }
        public String getName() { return name; } public String getSpecies() { return species; } public int getAge() { return age; }
    }

    // Section 1: First Steps — Cast a Map, Get a Typed Object

    @ParameterizedTest(name = "cast a map to an interface and read a property [{0}]")
    @EnumSource(Mode.class)
    void castMapReadProperty(Mode mode) {
        assertThat(evalAuto(mode, "((Pet) pet).name()",
                Map.of("pet", Map.of("name", "Luna", "species", "cat", "age", 3)), Pet.class))
                .isEqualTo("Luna");
    }

    @ParameterizedTest(name = "read multiple properties of different types [{0}]")
    @EnumSource(Mode.class)
    void readMultiplePropertyTypes(Mode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("pet", Map.of("name", "Max", "species", "dog", "age", 7)));
        assertThat(evalAuto(mode, "((Pet) pet).name()", vars, Pet.class)).isEqualTo("Max");
        assertThat(evalAuto(mode, "((Pet) pet).species()", vars, Pet.class)).isEqualTo("dog");
        assertThat(evalAuto(mode, "((Pet) pet).age()", vars, Pet.class)).isEqualTo(7);
    }

    @ParameterizedTest(name = "JavaBean-style getters work too [{0}]")
    @EnumSource(Mode.class)
    void javaBeanStyleGetters(Mode mode) {
        assertThat(evalAuto(mode, "((Owner) owner).getName()",
                Map.of("owner", Map.of("name", "Sarah Connor", "phone", "555-0199")), Owner.class))
                .isEqualTo("Sarah Connor");
    }

    // Section 2: Nested Proxying — Maps All the Way Down

    @ParameterizedTest(name = "nested map auto-proxies when return type is an interface [{0}]")
    @EnumSource(Mode.class)
    void nestedMapAutoProxies(Mode mode) {
        Map<String, Object> visit = Map.of("pet", Map.of("name", "Bella", "species", "dog", "age", 4),
                "owner", Map.of("name", "James Kirk", "phone", "555-1701"),
                "reason", "vaccination", "emergency", false);
        assertThat(evalAuto(mode, "((Visit) visit).pet().name()",
                Map.of("visit", visit), Visit.class, Pet.class, Owner.class))
                .isEqualTo("Bella");
    }

    @ParameterizedTest(name = "chain through two levels of nesting [{0}]")
    @EnumSource(Mode.class)
    void chainTwoLevelsDeep(Mode mode) {
        Map<String, Object> caseFile = Map.of(
                "visit", Map.of("pet", Map.of("name", "Mochi", "species", "rabbit", "age", 2),
                        "owner", Map.of("name", "Kenji Tanaka", "phone", "555-0042"),
                        "reason", "checkup", "emergency", false),
                "diagnosis", Map.of("condition", "healthy", "treatment", "none", "cost", 50.0),
                "veterinarian", "Dr. Chen");
        assertThat(evalAuto(mode, "((CaseFile) cf).visit().pet().name()",
                Map.of("cf", caseFile), CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class))
                .isEqualTo("Mochi");
    }

    @ParameterizedTest(name = "read a nested boolean — emergency flag [{0}]")
    @EnumSource(Mode.class)
    void nestedBoolean(Mode mode) {
        Map<String, Object> visit = Map.of("pet", Map.of("name", "Rex", "species", "dog", "age", 1),
                "owner", Map.of("name", "Ellen Ripley", "phone", "555-2122"),
                "reason", "broken leg", "emergency", true);
        assertThat(evalAuto(mode, "((Visit) visit).emergency()",
                Map.of("visit", visit), Visit.class, Pet.class, Owner.class))
                .isEqualTo(true);
    }

    // Section 3: Write-Through — The Map Stays the Map

    @ParameterizedTest(name = "setter writes through to the backing map [{0}]")
    @EnumSource(Mode.class)
    void setterWriteThrough(Mode mode) {
        Map<String, Object> ownerMap = new HashMap<>(Map.of("name", "John Wick", "phone", "555-0000"));
        evalAuto(mode, "((Owner) owner).setPhone(\"555-9999\")", Map.of("owner", ownerMap), Owner.class);
        assertThat(ownerMap.get("phone")).isEqualTo("555-9999");
    }

    @ParameterizedTest(name = "read after write returns updated value [{0}]")
    @EnumSource(Mode.class)
    void readAfterWrite(Mode mode) {
        Map<String, Object> ownerMap = new HashMap<>(Map.of("name", "John Wick", "phone", "555-0000"));
        Map<String, Object> vars = new HashMap<>(Map.of("owner", ownerMap));
        evalAuto(mode, "((Owner) owner).setPhone(\"555-1234\")", vars, Owner.class);
        assertThat(evalAuto(mode, "((Owner) owner).getPhone()", vars, Owner.class)).isEqualTo("555-1234");
    }

    // Section 4: Null Handling and Required Properties

    @ParameterizedTest(name = "casting null returns null [{0}]")
    @EnumSource(Mode.class)
    void castNullReturnsNull(Mode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pet", null);
        assertThat(evalAuto(mode, "((Pet) pet)", vars, Pet.class)).isNull();
    }

    @ParameterizedTest(name = "missing property returns null — no schema means no enforcement [{0}]")
    @EnumSource(Mode.class)
    void missingPropertyReturnsNull(Mode mode) {
        assertThat(evalAuto(mode, "((Pet) pet).species()",
                Map.of("pet", Map.of("name", "Ghost")), Pet.class)).isNull();
    }

    @ParameterizedTest(name = "MetaModel marks chipId required — absent throws [{0}]")
    @EnumSource(Mode.class)
    void requiredPropertyAbsentThrows(Mode mode) {
        MetaModel model = chipModel();
        assertThatThrownBy(() -> evalWithModel(mode, "((MicrochipRecord) pet).chipId()",
                model, Map.of("pet", Map.of()), MicrochipRecord.class))
                .satisfiesAnyOf(
                        t -> assertThat(t).isInstanceOf(TraitPropertyException.class),
                        t -> assertThat(t).hasRootCauseInstanceOf(TraitPropertyException.class));
    }

    @ParameterizedTest(name = "MetaModel marks chipId required — present succeeds [{0}]")
    @EnumSource(Mode.class)
    void requiredPropertyPresentSucceeds(Mode mode) {
        MetaModel model = chipModel();
        assertThat(evalWithModel(mode, "((MicrochipRecord) pet).chipId()",
                model, Map.of("pet", Map.of("chipId", "AVID-12345")), MicrochipRecord.class))
                .isEqualTo("AVID-12345");
    }

    // Section 5: Type Coercion — Flexible Data, Strict Types

    @ParameterizedTest(name = "integer coerces to double — vet bill stored as int [{0}]")
    @EnumSource(Mode.class)
    void integerCoercesToDouble(Mode mode) {
        Object result = evalAuto(mode, "((Diagnosis) d).cost()",
                Map.of("d", Map.of("condition", "sprain", "treatment", "rest", "cost", 75)), Diagnosis.class);
        assertThat(((Number) result).doubleValue()).isEqualTo(75.0);
    }

    @ParameterizedTest(name = "long coerces to int — age stored as long [{0}]")
    @EnumSource(Mode.class)
    void longCoercesToInt(Mode mode) {
        assertThat(evalAuto(mode, "((Pet) pet).age()",
                Map.of("pet", Map.of("name", "Whiskers", "species", "cat", "age", 5L)), Pet.class))
                .isEqualTo(5);
    }

    // Section 6: Multiple Views — Same Data, Different Shapes

    @ParameterizedTest(name = "same map, two views — BillingView and CaseFile [{0}]")
    @EnumSource(Mode.class)
    void sameMapDifferentViews(Mode mode) {
        Map<String, Object> cf = buildCaseFile();
        Map<String, Object> vars = new HashMap<>(Map.of("cf", cf));
        assertThat(evalAuto(mode, "((BillingView) cf).veterinarian()", vars, BillingView.class, Diagnosis.class))
                .isEqualTo("Dr. Strange");
        assertThat(evalAuto(mode, "((CaseFile) cf).veterinarian()", vars,
                CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class))
                .isEqualTo("Dr. Strange");
    }

    @ParameterizedTest(name = "PetSummary sees only name and age [{0}]")
    @EnumSource(Mode.class)
    void narrowViewSeesSubset(Mode mode) {
        Map<String, Object> vars = Map.of("pet", Map.of("name", "Nemo", "species", "fish", "age", 1));
        assertThat(evalAuto(mode, "((PetSummary) pet).name()", vars, PetSummary.class)).isEqualTo("Nemo");
        assertThat(evalAuto(mode, "((PetSummary) pet).age()", vars, PetSummary.class)).isEqualTo(1);
    }

    // Section 7: Proxy Identity — equals, hashCode, toString, traitTarget

    @ParameterizedTest(name = "two proxies over same map are equal [{0}]")
    @EnumSource(Mode.class)
    void proxyEquality(Mode mode) {
        Map<String, Object> data = Map.of("name", "Luna", "species", "cat", "age", 3);
        MetaModel model = petModel();
        Object proxy1 = TraitProxy.create(model, "Pet", data);
        Object proxy2 = TraitProxy.create(model, "Pet", data);
        assertThat(proxy1).isEqualTo(proxy2);
        assertThat(proxy1.hashCode()).isEqualTo(proxy2.hashCode());
    }

    @ParameterizedTest(name = "toString includes the type name [{0}]")
    @EnumSource(Mode.class)
    void proxyToString(Mode mode) {
        MetaModel model = petModel();
        assertThat(TraitProxy.create(model, "Pet", Map.of("name", "Luna", "species", "cat", "age", 3)).toString())
                .contains("Pet");
    }

    @ParameterizedTest(name = "traitTarget returns the backing map [{0}]")
    @EnumSource(Mode.class)
    void traitTargetReturnsBacking(Mode mode) {
        Map<String, Object> data = Map.of("name", "Luna", "species", "cat", "age", 3);
        Object proxy = TraitProxy.create(petModel(), "Pet", data);
        assertThat(proxy).isInstanceOf(TraitProxied.class);
        assertThat(((TraitProxied) proxy).traitTarget()).isSameAs(data);
    }

    // Section 8: Type Hierarchy — MetaModel Inheritance

    @ParameterizedTest(name = "supertype property accessible through subtype [{0}]")
    @EnumSource(Mode.class)
    void supertypePropertyAccess(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Animal.class, Animal.class.getName()));
        model.register(new TypeDescriptor("DomesticAnimal", null,
                Map.of("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
                        "owner", new PropertyDescriptor("owner", "String", Cardinality.SINGLE, false, false)),
                List.of("Animal")));
        assertThat(model.findProperty("DomesticAnimal", "species")).isNotNull();
        assertThat(model.findProperty("DomesticAnimal", "name")).isNotNull();
        assertThat(model.isSubtype("DomesticAnimal", "Animal")).isTrue();
    }

    @ParameterizedTest(name = "child property shadows parent [{0}]")
    @EnumSource(Mode.class)
    void childPropertyShadowsParent(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Base", null,
                Map.of("tag", new PropertyDescriptor("tag", "String", Cardinality.SINGLE, false, false)), List.of()));
        model.register(new TypeDescriptor("Child", null,
                Map.of("tag", new PropertyDescriptor("tag", "int", Cardinality.SINGLE, true, true)), List.of("Base")));
        assertThat(model.findProperty("Child", "tag").typeName()).isEqualTo("int");
        assertThat(model.findProperty("Base", "tag").typeName()).isEqualTo("String");
    }

    // Section 9: End-to-End — Emergency Clinic Visit

    @ParameterizedTest(name = "emergency visit — read pet name through three levels [{0}]")
    @EnumSource(Mode.class)
    void emergencyPetNameThreeLevels(Mode mode) {
        Class<?>[] all = {CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class};
        assertThat(evalAuto(mode, "((CaseFile) cf).visit().pet().name()",
                new HashMap<>(Map.of("cf", buildCaseFile())), all)).isEqualTo("Thor");
    }

    @ParameterizedTest(name = "emergency visit — check emergency flag [{0}]")
    @EnumSource(Mode.class)
    void emergencyFlag(Mode mode) {
        Class<?>[] all = {CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class};
        assertThat(evalAuto(mode, "((CaseFile) cf).visit().emergency()",
                new HashMap<>(Map.of("cf", buildCaseFile())), all)).isEqualTo(true);
    }

    @ParameterizedTest(name = "emergency visit — read diagnosis [{0}]")
    @EnumSource(Mode.class)
    void emergencyDiagnosis(Mode mode) {
        Class<?>[] all = {CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class};
        assertThat(evalAuto(mode, "((CaseFile) cf).diagnosis().condition()",
                new HashMap<>(Map.of("cf", buildCaseFile())), all)).isEqualTo("torn ACL");
    }

    @ParameterizedTest(name = "emergency visit — read veterinarian [{0}]")
    @EnumSource(Mode.class)
    void emergencyVeterinarian(Mode mode) {
        Class<?>[] all = {CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class};
        assertThat(evalAuto(mode, "((CaseFile) cf).veterinarian()",
                new HashMap<>(Map.of("cf", buildCaseFile())), all)).isEqualTo("Dr. Strange");
    }

    @ParameterizedTest(name = "update owner phone mid-visit, verify write-through [{0}]")
    @EnumSource(Mode.class)
    void updateOwnerPhoneMidVisit(Mode mode) {
        Map<String, Object> ownerMap = new HashMap<>(Map.of("name", "Tony Stark", "phone", "555-3000"));
        Map<String, Object> vars = new HashMap<>(Map.of("owner", ownerMap));
        evalAuto(mode, "((Owner) owner).setPhone(\"555-IRON\")", vars, Owner.class);
        assertThat(evalAuto(mode, "((Owner) owner).getPhone()", vars, Owner.class)).isEqualTo("555-IRON");
        assertThat(ownerMap.get("phone")).isEqualTo("555-IRON");
    }

    // Section 10: Cast Once, Use Everywhere — Block Expressions
    //
    // In practice you cast once and assign to a typed variable.
    // From that point on, all access is natural — no repeated casting.

    @ParameterizedTest(name = "cast once, access multiple properties without re-casting [{0}]")
    @EnumSource(Mode.class)
    void castOnceAccessMany(Mode mode) {
        Map<String, Object> data = Map.of("name", "Luna", "species", "cat", "age", 3);
        Map<String, Object> vars = new HashMap<>(Map.of("data", data));

        Object result = evalBlock(mode,
                                  "Pet p = (Pet) data; return p.name() + \" the \" + p.species() + \", age \" + p.age();",
                                  vars, Pet.class);

        assertThat(result).isEqualTo("Luna the cat, age 3");
    }

    @ParameterizedTest(name = "cast nested structure once, navigate freely [{0}]")
    @EnumSource(Mode.class)
    void castNestedNavigateFreely(Mode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("data", buildCaseFile()));
        Class<?>[]          all  = {CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class};

        Object result = evalBlock(mode,
                                  "CaseFile cf = (CaseFile) data; return cf.veterinarian() + \" treated \" + cf.visit().pet().name() + \" for \" + cf.diagnosis().condition();",
                                  vars, all);

        assertThat(result).isEqualTo("Dr. Strange treated Thor for torn ACL");
    }

    @ParameterizedTest(name = "assign nested proxy to variable, use it independently [{0}]")
    @EnumSource(Mode.class)
    void assignNestedProxyToVariable(Mode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("data", buildCaseFile()));
        Class<?>[]          all  = {CaseFile.class, Visit.class, Pet.class, Owner.class, Diagnosis.class};

        Object result = evalBlock(mode,
                                  "CaseFile cf = (CaseFile) data; Pet p = cf.visit().pet(); return p.name() + \" (\" + p.species() + \")\";",
                                  vars, all);

        assertThat(result).isEqualTo("Thor (dog)");
    }

    // Section 11: Property Access — Dots, Not Method Calls
    //
    // MVEL supports property-style access: foo.bar instead of foo.getBar().
    // This is the syntax from the #546 acceptance criteria. The proxy must
    // resolve dotted property access through the backing Map.

    @ParameterizedTest(name = "property access on proxy — dot syntax [{0}]")
    @EnumSource(Mode.class)
    void propertyAccessDotSyntax(Mode mode) {
        Map<String, Object> data = Map.of("name", "Luna", "species", "cat", "age", 3);

        Object result = evalAuto(mode, "((Pet) pet).name",
                                 Map.of("pet", data), Pet.class);

        assertThat(result).isEqualTo("Luna");
    }

    @ParameterizedTest(name = "nested property access — dot chain [{0}]")
    @EnumSource(Mode.class)
    void nestedPropertyAccessDotChain(Mode mode) {
        Map<String, Object> visit = Map.of(
                "pet", Map.of("name", "Bella", "species", "dog", "age", 4),
                "owner", Map.of("name", "James Kirk", "phone", "555-1701"),
                "reason", "vaccination", "emergency", false);

        Object result = evalAuto(mode, "((Visit) visit).pet.name",
                                 Map.of("visit", visit), Visit.class, Pet.class, Owner.class);

        assertThat(result).isEqualTo("Bella");
    }

    @ParameterizedTest(name = "issue #546 acceptance — funMap cast with nested property [{0}]")
    @EnumSource(Mode.class)
    void issue546AcceptanceCriteria(Mode mode) {
        Map<String, Object> bar    = Map.of("name", "dog");
        Map<String, Object> foo    = Map.of("bar", bar, "happy", true);
        Map<String, Object> funMap = new HashMap<>(Map.of("foo", foo));
        Map<String, Object> vars   = new HashMap<>(Map.of("funMap", funMap));

        Object barName = evalWithMapVar(mode, "((Foo) funMap[\"foo\"]).bar.name",
                                        "funMap", vars, Foo.class, Bar.class);

        assertThat(barName).isEqualTo("dog");
    }

    @ParameterizedTest(name = "issue #546 acceptance — happy method call [{0}]")
    @EnumSource(Mode.class)
    void issue546HappyMethodCall(Mode mode) {
        Map<String, Object> bar    = Map.of("name", "dog");
        Map<String, Object> foo    = Map.of("bar", bar, "happy", true);
        Map<String, Object> funMap = new HashMap<>(Map.of("foo", foo));
        Map<String, Object> vars   = new HashMap<>(Map.of("funMap", funMap));

        Object happy = evalWithMapVar(mode, "((Foo) funMap[\"foo\"]).happy()",
                                      "funMap", vars, Foo.class, Bar.class);

        assertThat(happy).isEqualTo(true);
    }

    public interface Foo {
        Bar bar();

        boolean happy();
    }

    public interface Bar {
        String name();
    }


    // Section 12: Declaration-Time Proxying — Declare Once, Use Everywhere
    //
    // When a variable is declared with an interface type, the proxy is created
    // at binding time. No cast needed — just access properties directly.

    @ParameterizedTest(name = "declared as Pet — pet.name() works without cast [{0}]")
    @EnumSource(Mode.class)
    void declaredTypeNoCast(Mode mode) {
        Map<String, Object> data = Map.of("name", "Luna", "species", "cat", "age", 3);
        Map<String, Object> vars = new HashMap<>(Map.of("pet", data));

        Object result = evalWithDeclaredType(mode, "pet.name()", "pet", Pet.class, vars, Pet.class);

        assertThat(result).isEqualTo("Luna");
    }

    @ParameterizedTest(name = "declared type — multiple property access [{0}]")
    @EnumSource(Mode.class)
    void declaredTypeMultipleProperties(Mode mode) {
        Map<String, Object> data = Map.of("name", "Max", "species", "dog", "age", 7);
        Map<String, Object> vars = new HashMap<>(Map.of("pet", data));

        assertThat(evalWithDeclaredType(mode, "pet.name()", "pet", Pet.class, vars, Pet.class)).isEqualTo("Max");
        assertThat(evalWithDeclaredType(mode, "pet.species()", "pet", Pet.class, vars, Pet.class)).isEqualTo("dog");
        assertThat(evalWithDeclaredType(mode, "pet.age()", "pet", Pet.class, vars, Pet.class)).isEqualTo(7);
    }

    @ParameterizedTest(name = "declared type — nested proxy works [{0}]")
    @EnumSource(Mode.class)
    void declaredTypeNestedProxy(Mode mode) {
        Map<String, Object> pet   = Map.of("name", "Bella", "species", "dog", "age", 4);
        Map<String, Object> owner = Map.of("name", "Kirk", "phone", "555-1701");
        Map<String, Object> visit = Map.of("pet", pet, "owner", owner, "reason", "checkup", "emergency", false);
        Map<String, Object> vars  = new HashMap<>(Map.of("visit", visit));

        Object result = evalWithDeclaredType(mode, "visit.pet().name()", "visit", Visit.class, vars,
                                             Visit.class, Pet.class, Owner.class);

        assertThat(result).isEqualTo("Bella");
    }

    // Section 13: Pure MetaModel — No Java Interfaces
    //
    // Types defined entirely in the MetaModel with no Java interface.
    // The cast returns a TraitView. Works in both interpreted and compiled modes.

    @ParameterizedTest(name = "pure MetaModel type — property access [{0}]")
    @EnumSource(Mode.class)
    void pureMetaModelPropertyAccess(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Sensor", null, Map.of(
                "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, false, false),
                "temperature", new PropertyDescriptor("temperature", "double", Cardinality.SINGLE, false, false),
                "location", new PropertyDescriptor("location", "String", Cardinality.SINGLE, false, false)
                                                                ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> sensor = Map.of("id", "SENS-001", "temperature", 22.5, "location", "Lab A");
        Map<String, Object> vars   = new HashMap<>(Map.of("data", sensor));

        Object id = evalWithModel(mode, "((Sensor) data).id", model, vars);
        assertThat(id).isEqualTo("SENS-001");
    }

    @ParameterizedTest(name = "pure MetaModel — required property enforced [{0}]")
    @EnumSource(Mode.class)
    void pureMetaModelRequiredProperty(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Sensor", null, Map.of(
                "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, true, false)
                                                                ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> vars = new HashMap<>(Map.of("data", Map.of()));

        assertThatThrownBy(() -> evalWithModel(mode, "((Sensor) data).id", model, vars))
                .satisfiesAnyOf(
                        t -> assertThat(t).isInstanceOf(TraitPropertyException.class),
                        t -> assertThat(t).hasRootCauseInstanceOf(TraitPropertyException.class));
    }

    // Section 14: Existing Cast Behaviour — Unchanged
    //
    // Trait proxying only activates for interface + Map. Standard casts
    // to concrete types, primitives, and String work exactly as before.

    @ParameterizedTest(name = "cast to String still works [{0}]")
    @EnumSource(Mode.class)
    void castToStringUnchanged(Mode mode) {
        assertThat(evalAuto(mode, "(String) x", Map.of("x", "hello"))).isEqualTo("hello");
    }

    @ParameterizedTest(name = "normal interface cast on matching object unchanged [{0}]")
    @EnumSource(Mode.class)
    void normalInterfaceCastUnchanged(Mode mode) {
        assertThat(evalAuto(mode, "((java.util.List) names).size()",
                Map.of("names", List.of("Luna", "Max", "Bella")))).isEqualTo(3);
    }

    // Section 15: Core Object + Dynamic Store — Fixed Core + Runtime Properties

    private MetaModel clinicalModel() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(AnimalRecord.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new InterfaceSchemaAdapter().fromSource(ClinicalPatient.class, ClinicalPatient.class.getName()));
        return mm;
    }

    @ParameterizedTest(name = "core property routes to the POJO getter [{0}]")
    @EnumSource(Mode.class)
    void corePropertyRoutesToPojoGetter(Mode mode) {
        MetaModel mm = clinicalModel();
        AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
        Map<String, Object> obs = new HashMap<>(Map.of(
            "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));
        ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);

        assertThat(evalWithDeclaredType(mode, "patient.getName()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo("Buddy");
        assertThat(evalWithDeclaredType(mode, "patient.getAge()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo(5);
    }

    @ParameterizedTest(name = "dynamic property routes to the Map store [{0}]")
    @EnumSource(Mode.class)
    void dynamicPropertyRoutesToMapStore(Mode mode) {
        MetaModel mm = clinicalModel();
        AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
        Map<String, Object> obs = new HashMap<>(Map.of(
            "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));
        ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);

        assertThat(evalWithDeclaredType(mode, "patient.getCondition()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo("Broken leg");
        assertThat(evalWithDeclaredType(mode, "patient.getCost()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo(350.0);
    }

    @ParameterizedTest(name = "core wins when dynamic store duplicates a core property [{0}]")
    @EnumSource(Mode.class)
    void coreWinsOnDuplicateProperty(Mode mode) {
        MetaModel mm = clinicalModel();
        AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
        Map<String, Object> obs = new HashMap<>(Map.of(
            "condition", "Broken leg", "treatment", "Splint", "cost", 350.0,
            "name", "Override"));
        ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);

        assertThat(evalWithDeclaredType(mode, "patient.getName()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo("Buddy");
    }

    @ParameterizedTest(name = "two patients from different cores and stores [{0}]")
    @EnumSource(Mode.class)
    void twoPatientsFromDifferentCoresAndStores(Mode mode) {
        MetaModel mm = clinicalModel();
        AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
        AnimalRecord whiskers = new AnimalRecord("Whiskers", "Cat", 3);
        Map<String, Object> buddyObs = new HashMap<>(Map.of(
            "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));
        Map<String, Object> whiskersObs = new HashMap<>(Map.of(
            "condition", "Ear infection", "treatment", "Drops", "cost", 120.0));
        ClinicalPatient p1 = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, buddyObs);
        ClinicalPatient p2 = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", whiskers, whiskersObs);

        assertThat(evalWithDeclaredType(mode, "p1.getName()", "p1", ClinicalPatient.class,
            Map.of("p1", p1), ClinicalPatient.class)).isEqualTo("Buddy");
        assertThat(evalWithDeclaredType(mode, "p2.getCondition()", "p2", ClinicalPatient.class,
            Map.of("p2", p2), ClinicalPatient.class)).isEqualTo("Ear infection");
    }

    @ParameterizedTest(name = "nested owner proxy from dynamic store [{0}]")
    @EnumSource(Mode.class)
    void nestedOwnerProxyFromDynamicStore(Mode mode) {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(AnimalRecord.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new InterfaceSchemaAdapter().fromSource(ClinicOwner.class, ClinicOwner.class.getName()));
        mm.register(new InterfaceSchemaAdapter().fromSource(DetailedPatient.class, DetailedPatient.class.getName()));
        AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
        Map<String, Object> obs = new HashMap<>(Map.of(
            "condition", "Broken leg",
            "owner", Map.of("ownerName", "Dr. Smith", "phone", "555-1234")));
        DetailedPatient patient = (DetailedPatient) TraitProxy.create(mm, "DetailedPatient", buddy, obs);

        assertThat(evalWithDeclaredType(mode, "patient.getOwner().getOwnerName()", "patient", DetailedPatient.class,
            Map.of("patient", patient), DetailedPatient.class, ClinicOwner.class)).isEqualTo("Dr. Smith");
    }

    @ParameterizedTest(name = "dynamic store changes are visible through the proxy [{0}]")
    @EnumSource(Mode.class)
    void dynamicStoreChangesVisibleThroughProxy(Mode mode) {
        MetaModel mm = clinicalModel();
        AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
        Map<String, Object> obs = new HashMap<>(Map.of(
            "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));
        ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);

        assertThat(evalWithDeclaredType(mode, "patient.getCost()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo(350.0);
        obs.put("cost", 500.0);
        assertThat(evalWithDeclaredType(mode, "patient.getCost()", "patient", ClinicalPatient.class,
            Map.of("patient", patient), ClinicalPatient.class)).isEqualTo(500.0);
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Helpers
    // ═══════════════════════════════════════════════════════════════════════

    private MetaModel petModel() {
        MetaModel m = new MetaModel();
        m.register(new InterfaceSchemaAdapter().fromSource(Pet.class, Pet.class.getName()));
        m.registerAccessor(Map.class, new MapDataAccessor());
        return m;
    }

    private MetaModel chipModel() {
        MetaModel m = new MetaModel();
        m.register(new TypeDescriptor("MicrochipRecord", MicrochipRecord.class, Map.of(
                "chipId", new PropertyDescriptor("chipId", "String", Cardinality.SINGLE, true, false)
        ), List.of()));
        m.registerAccessor(Map.class, new MapDataAccessor());
        return m;
    }

    private Map<String, Object> buildCaseFile() {
        return Map.of(
                "visit", Map.of("pet", Map.of("name", "Thor", "species", "dog", "age", 6),
                        "owner", Map.of("name", "Chris Hemsworth", "phone", "555-0616"),
                        "reason", "limping", "emergency", true),
                "diagnosis", Map.of("condition", "torn ACL", "treatment", "surgery", "cost", 3200.0),
                "veterinarian", "Dr. Strange");
    }

    private Object evalAuto(Mode mode, String expr, Map<String, Object> vars, Class<?>... traitTypes) {
        Map<String, Object> mv = new HashMap<>(vars);
        MVELBuilder.TypesBuilderCollector types = null;
        for (String key : vars.keySet()) {
            types = (types == null) ? MVELBuilder.TypesBuilder.add(key, Object.class) : types.add(key, Object.class);
        }
        MVELBuilder<Map<String, Object>, Void, Object> b = (types != null)
                ? MVEL.<Object>map(types).out(Object.class).expression(expr)
                : MVEL.<Object>map().out(Object.class).expression(expr);
        if (traitTypes.length > 0) b = b.importing(traitTypes);
        return (mode == Mode.INTERPRETED) ? b.interpreted().compile().eval(mv) : b.compile(Mode.COMPILED).eval(mv);
    }

    private Object evalWithModel(Mode mode, String expr, MetaModel model,
                                 Map<String, Object> vars, Class<?>... traitTypes) {
        Map<String, Object> mv = new HashMap<>(vars);
        MVELBuilder.TypesBuilderCollector types = null;
        for (String key : vars.keySet()) {
            types = (types == null) ? MVELBuilder.TypesBuilder.add(key, Object.class) : types.add(key, Object.class);
        }
        MVELBuilder<Map<String, Object>, Void, Object> b = (types != null)
                ? MVEL.<Object>map(types).out(Object.class).expression(expr)
                : MVEL.<Object>map().out(Object.class).expression(expr);
        b = b.importing(traitTypes).metaModel(model);
        return (mode == Mode.INTERPRETED) ? b.interpreted().compile().eval(mv) : b.compile(Mode.COMPILED).eval(mv);
    }

    private Object evalBlock(Mode mode, String block, Map<String, Object> vars, Class<?>... traitTypes) {
        Map<String, Object>               mv    = new HashMap<>(vars);
        MVELBuilder.TypesBuilderCollector types = null;
        for (String key : vars.keySet()) {
            types = (types == null) ? MVELBuilder.TypesBuilder.add(key, Object.class) : types.add(key, Object.class);
        }
        MVELBuilder<Map<String, Object>, Void, Object> b = (types != null)
                                                           ? MVEL.<Object>map(types).out(Object.class).block(block)
                                                           : MVEL.<Object>map().out(Object.class).block(block);
        if (traitTypes.length > 0) {b = b.importing(traitTypes);}
        return (mode == Mode.INTERPRETED) ? b.interpreted().compile().eval(mv) : b.compile(Mode.COMPILED).eval(mv);
    }

    private Object evalWithMapVar(Mode mode, String expr, String mapVarName,
                                  Map<String, Object> vars, Class<?>... traitTypes) {
        Map<String, Object>               mv    = new HashMap<>(vars);
        MVELBuilder.TypesBuilderCollector types = null;
        for (String key : vars.keySet()) {
            Class<?> varType = key.equals(mapVarName) ? Map.class : Object.class;
            types = (types == null) ? MVELBuilder.TypesBuilder.add(key, varType) : types.add(key, varType);
        }
        MVELBuilder<Map<String, Object>, Void, Object> b = MVEL.<Object>map(types).out(Object.class).expression(expr);
        if (traitTypes.length > 0) {b = b.importing(traitTypes);}
        return (mode == Mode.INTERPRETED) ? b.interpreted().compile().eval(mv) : b.compile(Mode.COMPILED).eval(mv);
    }

    private Object evalWithDeclaredType(Mode mode, String expr, String varName, Class<?> varType,
                                        Map<String, Object> vars, Class<?>... traitTypes) {
        Map<String, Object>                            mv    = new HashMap<>(vars);
        MVELBuilder.TypesBuilderCollector              types = MVELBuilder.TypesBuilder.add(varName, varType);
        MVELBuilder<Map<String, Object>, Void, Object> b     = MVEL.<Object>map(types).out(Object.class).expression(expr);
        if (traitTypes.length > 0) {b = b.importing(traitTypes);}
        return (mode == Mode.INTERPRETED) ? b.interpreted().compile().eval(mv) : b.compile(Mode.COMPILED).eval(mv);
    }

    // Section: Intersection Casts — (Foo & Bar) map creates multi-interface proxy

    public interface Customer { String getName(); int getLoyaltyPoints(); }
    public interface Billable { String getName(); String getBillingAddress(); }
    public interface Contactable { String getEmail(); String getPhone(); }

    @ParameterizedTest(name = "intersection cast creates proxy implementing both interfaces [{0}]")
    @EnumSource(Mode.class)
    void intersectionCastTwoInterfaces(Mode mode) {
        Map<String, Object> data = Map.of(
                "name", "Alice",
                "loyaltyPoints", 500,
                "billingAddress", "123 Main St");
        assertThat(evalAuto(mode, "((Customer & Billable) data).getName()",
                Map.of("data", data), Customer.class, Billable.class))
                .isEqualTo("Alice");
    }

    @ParameterizedTest(name = "intersection cast accesses properties from each interface [{0}]")
    @EnumSource(Mode.class)
    void intersectionCastAccessBothInterfaces(Mode mode) {
        Map<String, Object> data = Map.of(
                "name", "Bob",
                "loyaltyPoints", 300,
                "billingAddress", "456 Oak Ave");
        Map<String, Object> vars = Map.of("data", data);
        assertThat(evalAuto(mode, "((Customer & Billable) data).getLoyaltyPoints()",
                vars, Customer.class, Billable.class))
                .isEqualTo(300);
        assertThat(evalAuto(mode, "((Customer & Billable) data).getBillingAddress()",
                vars, Customer.class, Billable.class))
                .isEqualTo("456 Oak Ave");
    }

    @ParameterizedTest(name = "intersection cast with three interfaces [{0}]")
    @EnumSource(Mode.class)
    void intersectionCastThreeInterfaces(Mode mode) {
        Map<String, Object> data = Map.of(
                "name", "Carol",
                "loyaltyPoints", 100,
                "billingAddress", "789 Elm Dr",
                "email", "carol@example.com",
                "phone", "555-1234");
        assertThat(evalAuto(mode, "((Customer & Billable & Contactable) data).getEmail()",
                Map.of("data", data), Customer.class, Billable.class, Contactable.class))
                .isEqualTo("carol@example.com");
    }

    @ParameterizedTest(name = "intersection cast result passes instanceof for all interfaces [{0}]")
    @EnumSource(Mode.class)
    void intersectionCastInstanceOfAll(Mode mode) {
        Map<String, Object> data = Map.of(
                "name", "Dave",
                "loyaltyPoints", 200,
                "billingAddress", "101 Pine Ln");
        Map<String, Object> vars = Map.of("data", data);
        assertThat(evalAuto(mode, "((Customer & Billable) data) instanceof Customer",
                vars, Customer.class, Billable.class))
                .isEqualTo(true);
        assertThat(evalAuto(mode, "((Customer & Billable) data) instanceof Billable",
                vars, Customer.class, Billable.class))
                .isEqualTo(true);
    }
}
