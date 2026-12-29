package org.mvel3.sandbox;

import com.acme.shop.Archive;
import com.acme.shop.Box;
import com.acme.shop.Customer;
import com.acme.shop.GiftBox;
import com.acme.shop.Letterbox;
import com.acme.shop.Order;
import com.acme.shop.OrderLine;
import com.acme.shop.OrderLines;
import com.acme.shop.OrderStatus;
import com.acme.shop.Person;
import com.acme.shop.Plugins;
import com.acme.shop.PriceRule;
import com.acme.shop.Shipping;
import com.acme.shop.Voucher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mvel3.sandbox.MemberDescription.Flag;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** What the author of a policy can grant for the classes of a shop, and what is refused. */
class SandboxPolicyTest {

    private static final String ORDER = "com.acme.shop.Order";

    private static SandboxPolicy forType(Class<?> type, Consumer<MemberGrants> members) {
        return SandboxPolicy.named("shop").allow(type, members).build();
    }

    private static void assertRefused(Class<?> type, Consumer<MemberGrants> members, String... message) {
        assertThatThrownBy(() -> forType(type, members)).isInstanceOf(IllegalArgumentException.class).hasMessageContainingAll(message);
    }

    // -- the policy

    @Test
    void theExampleOfTheDesign() {
        SandboxPolicy pricing = SandboxPolicy.named("pricing-rules")
                .include(SandboxPolicy.VALUES)
                .allow(Order.class, m -> m.read("total", "customer")
                                          .write("discount")
                                          .call("addLine", String.class, int.class))
                .allow(Person.class, m -> m.read("name"))
                .build();

        MemberDescription total = pricing.types().property(ORDER, "total").orElseThrow();
        assertThat(total.javaName()).isEqualTo("getTotal");
        assertThat(total.returnType()).isEqualTo("java.math.BigDecimal");
        assertThat(pricing.member(total)).hasToString("public java.math.BigDecimal com.acme.shop.Order.getTotal()");
        assertThat(pricing.types().writer(ORDER, "discount").orElseThrow().parameterTypes()).containsExactly("java.math.BigDecimal");
        assertThat(pricing.types().property(ORDER, "discount")).isEmpty();
        assertThat(pricing.types().methods(ORDER, "addLine")).singleElement()
                                                             .extracting(MemberDescription::parameterTypes).isEqualTo(List.of("java.lang.String", "int"));
        assertThat(pricing.types().property(ORDER, "lines")).isEmpty();
        assertThat(pricing.warnings()).isEmpty();
    }

    @Test
    void anEmptyPolicyGrantsNothing() {
        SandboxPolicy empty = SandboxPolicy.named("empty").build();

        assertThat(empty.types().all()).isEmpty();
        assertThat(empty.features()).isEmpty();
        assertThat(empty.guarantees()).isEmpty();
        assertThat(empty.writeVariables()).isEmpty();
        assertThat(empty.limits()).isEqualTo(Limits.DEFAULT);
    }

    @Test
    void hostileRequiresTheGuaranteesAndGrantsNothing() {
        assertThat(SandboxPolicy.HOSTILE.guarantees()).containsExactly(Guarantee.SEPARATE_HEAP, Guarantee.HARD_STOP, Guarantee.OS_CONFINED);
        assertThat(SandboxPolicy.HOSTILE.types().all()).isEmpty();
        assertThat(SandboxPolicy.named("agent").include(SandboxPolicy.HOSTILE).build().guarantees()).hasSize(3);
    }

    @Test
    void aBuiltPolicyDoesNotChange() {
        SandboxPolicy.Builder builder = SandboxPolicy.named("shop").allow(Order.class, m -> m.read("total")).writeVariables("discount");
        SandboxPolicy         policy  = builder.build();
        String                before  = policy.fingerprint();

        builder.allow(Order.class, m -> m.read("status")).writeVariables("total").enable(Feature.DYNAMIC);

        assertThat(policy.types().property(ORDER, "status")).isEmpty();
        assertThat(policy.writeVariables()).containsExactly("discount");
        assertThat(policy.features()).isEmpty();
        assertThat(policy.fingerprint()).isEqualTo(before);
        assertThatThrownBy(() -> policy.writeVariables().add("total")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> policy.features().add(Feature.DYNAMIC)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> policy.types().all().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> policy.types().type(ORDER).orElseThrow().members().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void allMistakesAreReportedAtOnce() {
        assertThatThrownBy(() -> SandboxPolicy.named("shop")
                                              .allow(Order.class, m -> m.read("totl").call("addLine", String.class))
                                              .allow(System.class)
                                              .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContainingAll("'shop'", "com.acme.shop.Order: there is no property 'totl'", "addLine(String)", "java.lang.System: can never be granted");
    }

    // -- types

    @Test
    void aTypeWithoutMembersCanOnlyBeNamed() {
        TypeDescription type = SandboxPolicy.named("shop").allow(Order.class).build().types().type(ORDER).orElseThrow();

        assertThat(type.flags()).containsExactly(TypeDescription.Flag.NAMEABLE);
        assertThat(type.members()).isEmpty();
    }

    @Test
    void typesThatAScriptCannotNameAreRefused() throws Exception {
        for (Class<?> type : List.of(int.class, void.class, Order[].class, Class.forName("com.acme.shop.HiddenBase"),
                                     Class.forName("com.acme.shop.Plugins$Hidden$Inside"), Class.forName("sun.security.provider.Sun"))) {
            assertRefused(type, m -> {}, type.getName());
        }
        Class<?> hidden = MethodHandles.privateLookupIn(Person.class, MethodHandles.lookup()).defineHiddenClass(bytesOfPerson(), false).lookupClass();
        for (Class<?> type : List.of(Archive.anonymous().getClass(), Archive.local().getClass(), hidden)) {
            assertRefused(type, m -> {}, "a script cannot write its name");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "java.lang.Class", "java.lang.ClassLoader", "java.lang.Module", "java.lang.System", "java.lang.Runtime", "java.lang.Runtime$Version",
            "java.lang.Process", "java.lang.ProcessBuilder", "java.lang.ProcessHandle", "java.lang.Thread", "java.lang.Thread$Builder",
            "java.lang.reflect.Method", "java.lang.invoke.MethodHandles", "java.beans.Introspector", "java.io.ObjectInputStream",
            "java.lang.ModuleLayer", "java.lang.ThreadGroup", "java.lang.StackWalker", "java.util.ServiceLoader", "java.io.ObjectInput",
            "java.io.ObjectStreamClass", "java.rmi.MarshalledObject", "java.rmi.Naming", "java.rmi.registry.Registry", "java.rmi.registry.LocateRegistry",
            "java.security.SignedObject", "javax.crypto.SealedObject", "javax.naming.InitialContext", "javax.management.MBeanServer",
            "javax.management.MBeanServerFactory", "javax.naming.spi.NamingManager", "java.lang.foreign.Linker", "java.lang.instrument.Instrumentation",
            "javax.tools.ToolProvider", "com.sun.tools.attach.VirtualMachine", "jdk.internal.misc.Unsafe", "jdk.jshell.JShell", "sun.reflect.ReflectionFactory",
            "javax.script.ScriptEngineManager", "sun.misc.Unsafe", "java.net.URLClassLoader", "org.mvel3.MVEL", "org.mvel3.sandbox.SandboxPolicy",
            "org.mvel3.interpreter.Mvel3InterpreterVisitor", "org.mvel3.trait.ReflectiveDataAccessor", "org.mvel3.oopath.OOPathRuntime", "org.mvel3.units.ReifiedType", "com.acme.shop.Plugins$Loader", "com.acme.shop.Plugins$Worker"})
    void whatLeadsOutOfEverySandboxCanNeverBeGranted(String name) {
        Class<?> type;
        try {
            type = Class.forName(name, false, getClass().getClassLoader());
        } catch (ClassNotFoundException e) {
            // These are not there in Java 17
            assertThat(name).isIn("java.lang.Thread$Builder", "java.lang.foreign.Linker");
            return;
        }
        assertRefused(type, m -> {}, name + ": can never be granted");
    }

    /** A new package of MVEL fails here until someone decides whether a script may get at it. */
    @Test
    void eachPackageOfMvelIsForbiddenOrKnownToBeHarmless() throws Exception {
        List<String> harmless = List.of("org.mvel3.collections", "org.mvel3.graph", "org.mvel3.imperfect", "org.mvel3.operators", "org.mvel3.units");
        Path         root     = Path.of(SandboxPolicy.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Set<String>  packages;
        try (Stream<Path> files = Files.walk(root)) {
            packages = files.filter(f -> f.toString().endsWith(".class"))
                            .map(f -> root.relativize(f.getParent()).toString().replace('\\', '.').replace('/', '.'))
                            .collect(Collectors.toCollection(TreeSet::new));
        }

        assertThat(packages).contains("org.mvel3", "org.mvel3.trait")
                            .allMatch(p -> Forbidden.isListed(p) || harmless.stream().anyMatch(h -> p.equals(h) || p.startsWith(h + ".")));
    }

    @Test
    void theReasonNamesTheForbiddenSupertype() {
        assertRefused(Plugins.Loader.class, m -> {}, "as it is a java.lang.ClassLoader");
    }

    @Test
    void theClassObjectIsNotReachedThroughAnotherType() {
        assertRefused(Order.class, m -> m.call("getClass"), "getClass() can never be granted");
        assertRefused(Order.class, m -> m.read("class"), "getClass() can never be granted");
        assertRefused(Order.class, m -> m.readFrom("type", "getClass"), "getClass() can never be granted");
        assertRefused(Order.class, m -> m.call("wait", long.class), "can never be granted");
        assertRefused(PriceRule.class, m -> m.call("getClass"), "can never be granted");
    }

    @Test
    void twoClassesWithOneNameAreRefused() throws Exception {
        Class<?> twin = new ClassLoader(getClass().getClassLoader()) {
            Class<?> twin() throws IOException {
                byte[] bytes = bytesOfPerson();
                return defineClass("com.acme.shop.Person", bytes, 0, bytes.length);
            }
        }.twin();

        assertThatThrownBy(() -> SandboxPolicy.named("shop").allow(Person.class).allow(twin).build())
                .hasMessageContaining("two classes with this name");
        assertThatThrownBy(() -> SandboxPolicy.named("shop").allow(twin).allow(Customer.class).build())
                .as("the superclass of Customer").hasMessageContaining("two classes with this name");
    }

    private static byte[] bytesOfPerson() throws IOException {
        try (InputStream in = Person.class.getResourceAsStream("Person.class")) {
            return in.readAllBytes();
        }
    }

    @Test
    void noClassOfTheHostIsInitialised() {
        SandboxPolicy policy = forType(OrderStatus.class, m -> m.constant("OPEN", "INITIALISED").call("name"));

        policy.describe();
        policy.fingerprint();

        assertThat(policy.types().type("com.acme.shop.OrderStatus").orElseThrow().enumConstants()).containsExactly("OPEN", "SHIPPED");
        assertThat(System.getProperty("com.acme.shop.OrderStatus.initialised")).isNull();
    }

    // -- properties

    @Test
    void aPropertyIsReadFromAGetterAnIsMethodARecordComponentOrAField() {
        assertThat(forType(Order.class, m -> m.read("total")).types().property(ORDER, "total").orElseThrow().javaName()).isEqualTo("getTotal");
        assertThat(forType(Customer.class, m -> m.read("vip")).types().property("com.acme.shop.Customer", "vip").orElseThrow().javaName())
                .isEqualTo("isVip");
        assertThat(forType(OrderLine.class, m -> m.read("price")).types().property("com.acme.shop.OrderLine", "price").orElseThrow().javaName())
                .isEqualTo("price");
        MemberDescription note = forType(Order.class, m -> m.read("note")).types().property(ORDER, "note").orElseThrow();
        assertThat(note.has(Flag.FIELD)).isTrue();
        assertThat(note.returnType()).isEqualTo("java.lang.String");
    }

    @Test
    void anInheritedPropertyBelongsToTheTypeOfTheGrant() {
        MemberDescription name = forType(Customer.class, m -> m.read("name")).types().property("com.acme.shop.Customer", "name").orElseThrow();

        assertThat(name.owner()).isEqualTo("com.acme.shop.Customer");
        assertThat(name.declaredBy()).isEqualTo("com.acme.shop.Person");
    }

    @Test
    void whatIsNoPropertyCannotBeRead() {
        assertRefused(Order.class, m -> m.read("size"), "there is no property 'size'");
        assertRefused(Order.class, m -> m.read("urgent"), "there is no property 'urgent'");
        assertRefused(Order.class, m -> m.read("count"), "there is no property 'count'");
        assertRefused(Order.class, m -> m.read(""), "there is no property ''");
    }

    @Test
    void ifTwoMembersCouldBeThePropertyTheAuthorSaysWhich() {
        assertRefused(Order.class, m -> m.read("active"), "getActive() or isActive()", "readFrom");
        assertRefused(Order.class, m -> m.read("currency"), "getCurrency() or the field currency", "readFrom");

        SandboxPolicy policy = forType(Order.class, m -> m.readFrom("active", "isActive").readFrom("currency", "currency"));

        assertThat(policy.types().property(ORDER, "active").orElseThrow().returnType()).isEqualTo("boolean");
        assertThat(policy.types().property(ORDER, "currency").orElseThrow().has(Flag.FIELD)).isTrue();
    }

    @Test
    void readFromNamesAMemberThatExists() {
        assertRefused(Order.class, m -> m.readFrom("active", "hasActive"), "no public field or getter 'hasActive'");
        assertThat(forType(Order.class, m -> m.readFrom("lineCount", "size()")).types().property(ORDER, "lineCount").orElseThrow().javaName())
                .isEqualTo("size");
    }

    @Test
    void aPropertyIsWrittenByItsSetterOrField() {
        assertThat(forType(Order.class, m -> m.write("note")).types().writer(ORDER, "note").orElseThrow().has(Flag.FIELD)).isTrue();
        assertRefused(Order.class, m -> m.write("number"), "the field is final");
        assertRefused(Order.class, m -> m.write("total"), "there is no property 'total'");
        assertRefused(Order.class, m -> m.write("currency"), "setCurrency(String) or the field currency", "writeTo");
        assertThat(forType(Order.class, m -> m.writeTo("currency", "setCurrency")).types().writer(ORDER, "currency").orElseThrow().javaName())
                .isEqualTo("setCurrency");
    }

    @Test
    void severalSettersOfWhichNoneFitsAreRefused() {
        assertRefused(Archive.class, m -> m.write("limit"), "setLimit(String) or setLimit(int)", "writeTo");
    }

    @Test
    void aGetterOfAnInterfaceIsAProperty() {
        assertThat(forType(Shipping.Sender.class, m -> m.read("sender")).types().property("com.acme.shop.Shipping$Sender", "sender")).isPresent();
    }

    @Test
    void aHiddenFieldIsNotTakenFromTheSuperclass() {
        assertThat(forType(Shipping.Base.class, m -> m.read("label")).types().property("com.acme.shop.Shipping$Base", "label")).isPresent();
        assertRefused(Shipping.Hiding.class, m -> m.read("label"), "there is no property 'label'");
    }

    @Test
    void aCollectionCanOnlyBeChangedIfTheGrantSaysSo() {
        assertThat(forType(Order.class, m -> m.read("lines")).types().property(ORDER, "lines").orElseThrow().has(Flag.MUTABLE)).isFalse();
        assertThat(forType(Order.class, m -> m.readMutable("lines")).types().property(ORDER, "lines").orElseThrow().has(Flag.MUTABLE)).isTrue();
        assertRefused(Order.class, m -> m.readMutable("total"), "for collections and maps");
    }

    @Test
    void collectionsOfTheJdkAreDescribedByTheirInterfaces() {
        TypeDescriptions types = forType(Order.class, m -> m.read("lines", "linesByArticle")).types();

        assertThat(types.property(ORDER, "lines").orElseThrow().genericReturnType()).isEqualTo("java.util.List<com.acme.shop.OrderLine>");
        assertThat(types.property(ORDER, "linesByArticle").orElseThrow().genericReturnType())
                .isEqualTo("java.util.Map<java.lang.String, java.util.List<com.acme.shop.OrderLine>>");
        assertThat(types.type("java.util.ArrayList")).isEmpty();

        TypeDescriptions archive = forType(Archive.class, m -> m.read("numbers", "queue", "byNumber")).types();
        assertThat(archive.property("com.acme.shop.Archive", "numbers").orElseThrow().returnType()).isEqualTo("java.util.Set");
        assertThat(archive.property("com.acme.shop.Archive", "queue").orElseThrow().returnType()).isEqualTo("java.util.Deque");
        assertThat(archive.property("com.acme.shop.Archive", "byNumber").orElseThrow().returnType()).isEqualTo("java.util.Map");
    }

    @Test
    void methodsThatLookTheSameToAScriptCannotBothBeGranted() {
        assertRefused(Archive.class, m -> m.call("save", ArrayList.class).call("save", LinkedList.class),
                      "save is granted twice, as save(ArrayList) and save(LinkedList)");

        SandboxPolicy array  = forType(Archive.class, m -> m.call("save", ArrayList.class));
        SandboxPolicy linked = forType(Archive.class, m -> m.call("save", LinkedList.class));

        assertThat(array.types().methods("com.acme.shop.Archive", "save").get(0).descriptor()).isEqualTo("(Ljava/util/ArrayList;)V");
        assertThat(array.fingerprint()).isNotEqualTo(linked.fingerprint());
    }

    // -- methods, constructors, constants

    @Test
    void aMethodIsGrantedByItsExactSignature() {
        SandboxPolicy policy = forType(Order.class, m -> m.call("addLine", OrderLine.class));

        assertThat(policy.types().methods(ORDER, "addLine")).hasSize(1);
        assertRefused(Order.class, m -> m.call("addLine", String.class, Integer.class),
                      "there is no method addLine(String, Integer), only addLine(OrderLine), addLine(String, int)");
        assertRefused(Order.class, m -> m.call("cancel"), "there is no method cancel()");
    }

    @Test
    void aGenericMethodKeepsItsTypeParameters() {
        MemberDescription cast = forType(Order.class, m -> m.call("cast", Person.class)).types().methods(ORDER, "cast").get(0);

        assertThat(cast.typeParameters()).containsExactly("T extends com.acme.shop.Person");
        assertThat(cast.genericParameterTypes()).containsExactly("T");
        assertThat(cast.parameterTypes()).containsExactly("com.acme.shop.Person");
    }

    @Test
    void aConstructorIsGrantedByItsExactSignature() {
        SandboxPolicy policy = forType(Order.class, m -> m.construct(Customer.class, int[].class));

        assertThat(policy.types().constructors(ORDER)).singleElement().satisfies(c -> {
            assertThat(c.has(Flag.VARARGS)).isTrue();
            assertThat(c.returnType()).isEqualTo(ORDER);
        });
        assertRefused(Order.class, m -> m.construct(String.class), "there is no constructor new(String), only new(), new(Customer, int[])");
        assertRefused(PriceRule.class, m -> m.construct(), "an abstract type has no constructor");
        assertRefused(Archive.Shelf.class, m -> m.construct(Archive.class, String.class), "an inner class");
    }

    @Test
    void constantsAreStaticAndFinal() {
        assertThat(forType(Order.class, m -> m.constant("MAX_LINES")).types().constant(ORDER, "MAX_LINES").orElseThrow().returnType()).isEqualTo("int");
        assertRefused(Order.class, m -> m.constant("count"), "'count' is not a constant");
        assertRefused(Order.class, m -> m.constant("number"), "'number' is not a constant");
        assertRefused(Order.class, m -> m.constant("MIN_LINES"), "there is no constant 'MIN_LINES'");
    }

    @Test
    void methodsThatTheCompilerAddedForGenericsDoNotExist() {
        assertRefused(GiftBox.class, m -> m.call("put", Object.class), "only put(OrderLine)");
        assertThat(forType(GiftBox.class, m -> m.read("content")).types().property("com.acme.shop.GiftBox", "content").orElseThrow().returnType())
                .isEqualTo("com.acme.shop.OrderLine");
        assertThat(forType(Box.class, m -> m.call("put", Object.class)).types().methods("com.acme.shop.Box", "put")).hasSize(1);
    }

    @Test
    void anOverloadBesideAnInheritedMethodDoesNotHideIt() {
        assertThat(forType(Letterbox.class, m -> m.call("put", Object.class).call("put", String.class)).types()
                           .methods("com.acme.shop.Letterbox", "put")).hasSize(2);
        assertThat(forType(Letterbox.class, m -> m.call("putAll", List.class)).types().methods("com.acme.shop.Letterbox", "putAll")).hasSize(1);
    }

    @Test
    void membersOfTypesThatAreNotPublicNeedABridge() {
        assertThat(forType(Voucher.class, m -> m.read("amount")).types().property("com.acme.shop.Voucher", "amount").orElseThrow().declaredBy())
                .isEqualTo("com.acme.shop.Voucher");
        assertRefused(Voucher.class, m -> m.read("code"), "com.acme.shop.HiddenBase, which declares it, is not public");
        assertRefused(Voucher.class, m -> m.read("days"), "com.acme.shop.HiddenDefaults, which declares it, is not public");
    }

    @Test
    void anInterfaceHasTheMethodsOfObject() {
        assertThat(forType(PriceRule.class, m -> m.call("toString").call("equals", Object.class).call("hashCode")).types()
                           .methods("com.acme.shop.PriceRule", "toString")).hasSize(1);
    }

    @Test
    void implementNeedsAFeature() {
        assertRefused(PriceRule.class, m -> m.implement(), "implement() needs Feature.HOST_CALLBACKS");

        SandboxPolicy policy = SandboxPolicy.named("shop").enable(Feature.HOST_CALLBACKS).allow(PriceRule.class, m -> m.implement()).build();

        TypeDescription rule = policy.types().type("com.acme.shop.PriceRule").orElseThrow();
        assertThat(rule.has(TypeDescription.Flag.IMPLEMENTABLE)).isTrue();
        assertThat(rule.functionalMethod().name()).isEqualTo("apply");
        assertThat(rule.abstractMethods()).extracting(MemberDescription::name).containsExactly("apply");
        assertThat(policy.types().methods("com.acme.shop.PriceRule", "apply")).as("implementing is not calling").isEmpty();
    }

    private static TypeDescription implementing(Class<?> type) {
        return SandboxPolicy.named("shop").enable(Feature.HOST_CALLBACKS).allow(type, m -> m.implement()).build().types().type(type.getName()).orElseThrow();
    }

    @Test
    void protectedMethodsHaveToBeImplementedToo() {
        assertThat(implementing(Shipping.Carrier.class).abstractMethods()).extracting(MemberDescription::name, m -> m.has(Flag.PROTECTED))
                                                                          .containsExactly(tuple("name", false), tuple("load", true));
        assertThatThrownBy(() -> implementing(Shipping.LocalCarrier.class)).hasMessageContaining("'load' is neither public nor protected");
    }

    @Test
    void aLambdaImplementsExactlyOneMethod() {
        assertThat(implementing(Shipping.ParcelListener.class).functionalMethod().parameterTypes()).containsExactly("com.acme.shop.Shipping$Parcel");
        assertThat(implementing(Shipping.TwoListeners.class).functionalMethod()).isNull();
        assertThat(implementing(Shipping.TwoListeners.class).abstractMethods()).hasSize(2);
    }

    @Test
    void whatAnImplementationReceivesIsWarnedAbout() {
        SandboxPolicy policy = SandboxPolicy.named("shop").enable(Feature.HOST_CALLBACKS).allow(Shipping.Extension.class, m -> m.implement()).build();

        assertThat(policy.warnings()).singleElement().asString().contains("implementing 'install'", "java.lang.ClassLoader");
    }

    @Test
    void finalTypesCannotBeImplemented() {
        for (Class<?> type : List.of(OrderLine.class, OrderStatus.class, Plugins.class)) {
            assertThatThrownBy(() -> SandboxPolicy.named("shop").enable(Feature.HOST_CALLBACKS).allow(type, m -> m.implement()).build())
                    .hasMessageContaining("cannot be implemented");
        }
    }

    @Test
    void membersThatGiveAClassAreWarnedAbout() {
        SandboxPolicy policy = forType(Order.class, m -> m.read("plugins", "total"));

        assertThat(policy.warnings()).singleElement().asString().contains("'plugins'", "java.lang.Class");
        assertThat(forType(Archive.class, m -> m.read("types")).warnings()).as("in an array").hasSize(1);
    }

    // -- values

    @Test
    void membersOfValuesCannotBeGrantedAgain() {
        for (Class<?> type : List.of(String.class, Object.class, AbstractCollection.class, Enum.class, java.time.chrono.ChronoLocalDate.class)) {
            assertRefused(type, m -> m.call("toString"), type.getName(), "without being charged");
        }
    }

    @Test
    void typesOfTheHostGetNothingFromValues() {
        TypeDescriptions types = SandboxPolicy.named("shop").include(SandboxPolicy.VALUES).allow(Order.class).allow(OrderLines.class).build().types();

        assertThat(types.methods("java.util.ArrayList", "clear")).hasSize(1);
        assertThat(types.methods("com.acme.shop.OrderLines", "clear")).isEmpty();
        assertThat(types.methods(ORDER, "compareTo")).isEmpty();
        assertThat(types.methods(ORDER, "toString")).isEmpty();
        assertThat(forType(OrderLines.class, m -> m.call("clear")).types().methods("com.acme.shop.OrderLines", "clear")).hasSize(1);
    }

    // -- lookup and include

    @Test
    void aGrantIsInheritedIfItsTypeIsAllowed() {
        SandboxPolicy both = SandboxPolicy.named("shop").allow(Customer.class).allow(Person.class, m -> m.read("name")).build();
        SandboxPolicy one  = SandboxPolicy.named("shop").allow(Customer.class).build();

        assertThat(both.types().property("com.acme.shop.Customer", "name")).isPresent();
        assertThat(one.types().property("com.acme.shop.Customer", "name")).isEmpty();
    }

    @Test
    void twoSupertypesCannotGiveAPropertyTwoMeanings() {
        SandboxPolicy.Builder builder = SandboxPolicy.named("shop").allow(Shipping.Parcel.class)
                                                     .allow(Shipping.Sender.class, m -> m.readFrom("name", "getSender"))
                                                     .allow(Shipping.Receiver.class, m -> m.readFrom("name", "getReceiver"));

        assertThatThrownBy(builder::build).hasMessageContaining("com.acme.shop.Shipping$Parcel: 'name' has two meanings");

        builder.allow(Shipping.Parcel.class, m -> m.readFrom("name", "getReceiver"));
        assertThat(builder.build().types().property("com.acme.shop.Shipping$Tracked", "name")).as("not known to the policy").isEmpty();
        assertThat(builder.allow(Shipping.Tracked.class).build().types().property("com.acme.shop.Shipping$Tracked", "name").orElseThrow().javaName())
                .isEqualTo("getReceiver");
    }

    @Test
    void twoSupertypesCannotGiveACallTwoMeanings() {
        assertThatThrownBy(() -> SandboxPolicy.named("shop").allow(Shipping.Labels.class).allow(Shipping.Labelled.class, m -> m.write("label"))
                                              .allow(Shipping.Numbered.class, m -> m.write("label")).build())
                .hasMessageContaining("Shipping$Labels: 'label' has two meanings");
        assertThatThrownBy(() -> SandboxPolicy.named("shop").allow(Shipping.Labels.class)
                                              .allow(Shipping.Labelled.class, m -> m.call("archive", ArrayList.class))
                                              .allow(Shipping.Numbered.class, m -> m.call("archive", LinkedList.class)).build())
                .hasMessageContaining("Shipping$Labels: 'archive' has two meanings");
    }

    @Test
    void aHiddenStaticMethodOrFieldNeedsAGrantOfItsOwn() {
        SandboxPolicy.Builder method = SandboxPolicy.named("shop").allow(Shipping.Harbour.class).allow(Shipping.Depot.class, m -> m.call("kind"));
        SandboxPolicy.Builder field  = SandboxPolicy.named("shop").allow(Shipping.Harbour.class).allow(Shipping.Depot.class, m -> m.read("place"));

        assertThatThrownBy(method::build).hasMessageContaining("Shipping$Harbour: 'kind' is granted for com.acme.shop.Shipping$Depot");
        assertThatThrownBy(field::build).hasMessageContaining("Shipping$Harbour: 'place' is granted for com.acme.shop.Shipping$Depot");

        assertThat(field.allow(Shipping.Harbour.class, m -> m.read("place")).build().types()
                        .property("com.acme.shop.Shipping$Harbour", "place").orElseThrow().declaredBy()).isEqualTo("com.acme.shop.Shipping$Harbour");
    }

    @Test
    void theSameMethodFromTwoSupertypesHasOneMeaning() {
        assertThat(SandboxPolicy.named("shop").allow(Shipping.Parcel.class)
                                .allow(Shipping.Sender.class, m -> m.call("toString").read("sender"))
                                .allow(Shipping.Receiver.class, m -> m.call("toString").read("receiver"))
                                .build().types().methods("com.acme.shop.Shipping$Parcel", "toString")).hasSize(1);
    }

    @Test
    void staticMethodsOfAnInterfaceAreNotInheritedButItsConstantsAre() {
        TypeDescriptions types = SandboxPolicy.named("shop").allow(Shipping.Parcel.class)
                                              .allow(Shipping.Sender.class, m -> m.call("help").constant("PREFIX")).build().types();

        assertThat(types.methods("com.acme.shop.Shipping$Sender", "help")).hasSize(1);
        assertThat(types.methods("com.acme.shop.Shipping$Parcel", "help")).isEmpty();
        assertThat(types.constant("com.acme.shop.Shipping$Parcel", "PREFIX")).isPresent();
    }

    @Test
    void aMissingClassIsAMistakeOfThePolicy() throws Exception {
        ClassLoader withoutOrderLine = new ClassLoader(ClassLoader.getPlatformClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (!name.startsWith("com.acme.shop.") || name.endsWith("OrderLine")) {throw new ClassNotFoundException(name);}
                try (InputStream in = Person.class.getResourceAsStream(name.substring(name.lastIndexOf('.') + 1) + ".class")) {
                    byte[] bytes = in.readAllBytes();
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        };

        assertRefused(withoutOrderLine.loadClass(ORDER), m -> m.read("total"), "a class is missing", "OrderLine");
        assertRefused(withoutOrderLine.loadClass("com.acme.shop.GiftBox"), m -> {}, "a class is missing", "OrderLine");
    }

    @Test
    void aVariableHasANameThatAScriptCanWrite() {
        for (String name : List.of("", "a b", "1a", "x\n", "\ud800")) {
            assertThatThrownBy(() -> SandboxPolicy.named("shop").writeVariables(name)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(SandboxPolicy.named("shop").writeVariables("größe", "$x1").build().writeVariables()).hasSize(2);
    }

    @Test
    void aGrantDoesNotReachTheSupertype() {
        assertThat(forType(Customer.class, m -> m.read("name")).types().property("com.acme.shop.Person", "name")).isEmpty();
    }

    @Test
    void aTypeThatIsOnlyMentionedHasNoMembersAndNoName() {
        TypeDescription customer = forType(Order.class, m -> m.read("customer")).types().type("com.acme.shop.Customer").orElseThrow();

        assertThat(customer.flags()).isEmpty();
        assertThat(customer.members()).isEmpty();
        assertThat(customer.supertypes()).containsExactly("com.acme.shop.Person");
    }

    @Test
    void includeAddsAllButTheLimits() {
        SandboxPolicy reading = SandboxPolicy.named("reading").allow(Order.class, m -> m.read("total")).enable(Feature.DYNAMIC)
                                             .require(Guarantee.HARD_STOP).writeVariables("result").limits(Limits.DEFAULT.withSteps(5)).build();

        SandboxPolicy policy = SandboxPolicy.named("shop").allow(Order.class, m -> m.write("note")).include(reading).build();

        assertThat(policy.types().property(ORDER, "total")).isPresent();
        assertThat(policy.types().writer(ORDER, "note")).isPresent();
        assertThat(policy.features()).containsExactly(Feature.DYNAMIC);
        assertThat(policy.guarantees()).containsExactly(Guarantee.HARD_STOP);
        assertThat(policy.writeVariables()).containsExactly("result");
        assertThat(policy.limits()).isEqualTo(Limits.DEFAULT);
    }

    @Test
    void readAndReadMutableTogetherAreMutableWithAWarning() {
        SandboxPolicy reading = forType(Order.class, m -> m.read("lines"));
        SandboxPolicy writing = forType(Order.class, m -> m.readMutable("lines"));

        for (List<SandboxPolicy> order : List.of(List.of(reading, writing), List.of(writing, reading))) {
            SandboxPolicy policy = SandboxPolicy.named("both").include(order.get(0)).include(order.get(1)).build();

            assertThat(policy.types().property(ORDER, "lines").orElseThrow().has(Flag.MUTABLE)).isTrue();
            assertThat(policy.warnings()).singleElement().asString().contains("'lines'");
        }
    }

    @Test
    void onePropertyCannotHaveTwoMeanings() {
        SandboxPolicy getter = forType(Order.class, m -> m.readFrom("active", "getActive"));

        assertThatThrownBy(() -> SandboxPolicy.named("both").include(getter).allow(Order.class, m -> m.readFrom("active", "isActive")).build())
                .hasMessageContaining("active is granted twice");
    }

    @Test
    void implementCanBeIncludedWithItsFeature() {
        SandboxPolicy callbacks = SandboxPolicy.named("callbacks").enable(Feature.HOST_CALLBACKS).allow(PriceRule.class, m -> m.implement()).build();

        TypeDescription rule = SandboxPolicy.named("shop").include(callbacks).build().types().type("com.acme.shop.PriceRule").orElseThrow();

        assertThat(rule.has(TypeDescription.Flag.IMPLEMENTABLE)).isTrue();
        assertThat(rule.functionalMethod().returnType()).isEqualTo(BigDecimal.class.getName());
    }
}
