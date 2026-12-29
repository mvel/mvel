package org.mvel3.sandbox;

import com.sun.source.util.JavacTask;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.ToolProvider;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Someone has decided on each public member of Java 17. The compiler is asked for them, as it knows Java 17 on each JDK. */
class ValuesListCompleteTest {

    private static Elements elements;
    private static Types    types;

    @BeforeAll
    static void askTheCompilerAboutJava17() {
        JavacTask task = (JavacTask) ToolProvider.getSystemJavaCompiler()
                                                 .getTask(null, null, null, List.of("--release", "17"), List.of("java.lang.Object"), null);
        elements = task.getElements();
        types    = task.getTypes();
    }

    @Test
    void eachMemberHasADecision() {
        assertThat(undecided(ValuesList.get())).isEmpty();
    }

    @Test
    void theFileNamesNoMemberThatDoesNotExist() {
        List<String> unknown = new ArrayList<>();
        for (ValuesList.Entry entry : ValuesList.get().entries()) {
            Set<String> signatures = entry.group.stream().flatMap(e -> members(e).keySet().stream()).collect(Collectors.toSet());
            Set<String> names      = signatures.stream().map(ValuesList::nameOf).collect(Collectors.toSet());
            for (String decided : entry.decisions.keySet()) {
                if (!signatures.contains(decided) && !names.contains(decided)) {unknown.add(entry.type.getName() + " " + decided);}
            }
        }
        assertThat(unknown).isEmpty();
    }

    @Test
    void theCheckFindsAMissingMember() {
        ValuesList withoutTrim = new ValuesList(ValuesList.get().text().replace(" trim() ", " "));

        assertThat(undecided(withoutTrim)).containsExactly("java.lang.String trim()");
    }

    private static List<String> undecided(ValuesList list) {
        Map<String, ValuesList.Entry> byName = list.entries().stream().collect(Collectors.toMap(e -> e.type.getCanonicalName(), Function.identity()));
        List<String>                  result = new ArrayList<>();
        for (ValuesList.Entry entry : list.entries()) {
            members(entry).forEach((signature, member) -> {
                boolean inheritable = member.getKind() == ElementKind.METHOD && !member.getModifiers().contains(Modifier.STATIC);
                boolean decided     = entry.decides(signature)
                                      || inheritable && supertypes(element(entry)).stream().map(byName::get).anyMatch(e -> e != null && e.decides(signature));
                if (!decided) {result.add(entry.type.getName() + " " + signature);}
            });
        }
        return result;
    }

    private static TypeElement element(ValuesList.Entry entry) {
        return elements.getTypeElement(entry.type.getCanonicalName());
    }

    private static Map<String, Element> members(ValuesList.Entry entry) {
        TypeElement type = element(entry);
        return elements.getAllMembers(type).stream()
                       .filter(m -> m.getModifiers().contains(Modifier.PUBLIC))
                       .filter(m -> m.getKind() == ElementKind.METHOD || m.getKind() == ElementKind.CONSTRUCTOR || m.getKind().isField())
                       .collect(Collectors.toMap(ValuesListCompleteTest::signature, Function.identity(), (a, b) -> a));
    }

    private static Set<String> supertypes(TypeElement type) {
        Set<String> result = new LinkedHashSet<>(Set.of("java.lang.Object"));
        for (TypeMirror parent : types.directSupertypes(type.asType())) {
            TypeElement element = (TypeElement) ((DeclaredType) parent).asElement();
            result.add(element.getQualifiedName().toString());
            result.addAll(supertypes(element));
        }
        return result;
    }

    private static String signature(Element member) {
        if (!(member instanceof ExecutableElement executable)) {return member.getSimpleName().toString();}
        String name = member.getKind() == ElementKind.CONSTRUCTOR ? "new" : member.getSimpleName().toString();
        return name + executable.getParameters().stream().map(p -> simple(types.erasure(p.asType()))).collect(Collectors.joining(",", "(", ")"));
    }

    private static String simple(TypeMirror type) {
        if (type instanceof ArrayType array) {return simple(array.getComponentType()) + "[]";}
        return type instanceof DeclaredType declared ? declared.asElement().getSimpleName().toString() : type.toString();
    }
}
