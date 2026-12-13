package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReifiedTypeTest {

    private final ClassLoader cl = getClass().getClassLoader();

    // --- Simple (non-generic) types ---

    @Test
    void parseSimpleType() {
        ReifiedType type = ReifiedType.parse("String", cl);
        assertThat(type.rawType()).isEqualTo(String.class);
        assertThat(type.arity()).isZero();
        assertThat(type.typeArgs()).isEmpty();
        assertThat(type.signatureKey()).isEqualTo("String");
        assertThat(type.isTuple()).isFalse();
    }

    @Test
    void parsePrimitiveWrapperBySimpleName() {
        ReifiedType type = ReifiedType.parse("Integer", cl);
        assertThat(type.rawType()).isEqualTo(Integer.class);
        assertThat(type.arity()).isZero();
    }

    @Test
    void parseBooleanType() {
        ReifiedType type = ReifiedType.parse("Boolean", cl);
        assertThat(type.rawType()).isEqualTo(Boolean.class);
    }

    // --- Tuple types ---

    @Test
    void parseTupleTwoComponents() {
        ReifiedType type = ReifiedType.parse("(String, Integer)", cl);
        assertThat(type.isTuple()).isTrue();
        assertThat(type.arity()).isEqualTo(2);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
        assertThat(type.signatureKey()).isEqualTo("(String, Integer)");
    }

    @Test
    void parseTupleThreeComponents() {
        ReifiedType type = ReifiedType.parse("(String, Integer, Boolean)", cl);
        assertThat(type.isTuple()).isTrue();
        assertThat(type.arity()).isEqualTo(3);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
        assertThat(type.typeArg(2).rawType()).isEqualTo(Boolean.class);
    }

    @Test
    void tupleRawTypeIsNull() {
        ReifiedType type = ReifiedType.parse("(String, Integer)", cl);
        assertThat(type.rawType()).isNull();
    }

    // --- Generic types ---

    @Test
    void parseGenericSingleArg() {
        ReifiedType type = ReifiedType.parse("List<String>", cl);
        assertThat(type.rawType()).isEqualTo(List.class);
        assertThat(type.arity()).isEqualTo(1);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.isTuple()).isFalse();
    }

    @Test
    void parseGenericTwoArgs() {
        ReifiedType type = ReifiedType.parse("Map<String, Integer>", cl);
        assertThat(type.rawType()).isEqualTo(Map.class);
        assertThat(type.arity()).isEqualTo(2);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
    }

    @Test
    void parseNestedGenerics() {
        ReifiedType type = ReifiedType.parse("Map<String, List<Integer>>", cl);
        assertThat(type.rawType()).isEqualTo(Map.class);
        assertThat(type.arity()).isEqualTo(2);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);

        ReifiedType innerList = type.typeArg(1);
        assertThat(innerList.rawType()).isEqualTo(List.class);
        assertThat(innerList.arity()).isEqualTo(1);
        assertThat(innerList.typeArg(0).rawType()).isEqualTo(Integer.class);
    }

    @Test
    void parseDeeplyNestedGenerics() {
        ReifiedType type = ReifiedType.parse("Map<String, Map<Integer, List<Boolean>>>", cl);
        assertThat(type.rawType()).isEqualTo(Map.class);

        ReifiedType innerMap = type.typeArg(1);
        assertThat(innerMap.rawType()).isEqualTo(Map.class);
        assertThat(innerMap.typeArg(0).rawType()).isEqualTo(Integer.class);

        ReifiedType innerList = innerMap.typeArg(1);
        assertThat(innerList.rawType()).isEqualTo(List.class);
        assertThat(innerList.typeArg(0).rawType()).isEqualTo(Boolean.class);
    }

    @Test
    void parseSetGeneric() {
        ReifiedType type = ReifiedType.parse("Set<String>", cl);
        assertThat(type.rawType()).isEqualTo(Set.class);
        assertThat(type.arity()).isEqualTo(1);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
    }

    // --- Signature key preservation ---

    @Test
    void signatureKeyPreservedForGeneric() {
        String key = "Map<String, Integer>";
        ReifiedType type = ReifiedType.parse(key, cl);
        assertThat(type.signatureKey()).isEqualTo(key);
    }

    @Test
    void signatureKeyPreservedForTuple() {
        String key = "(String, Integer, Boolean)";
        ReifiedType type = ReifiedType.parse(key, cl);
        assertThat(type.signatureKey()).isEqualTo(key);
    }

    // --- typeArg bounds ---

    @Test
    void typeArgOutOfBoundsThrows() {
        ReifiedType type = ReifiedType.parse("List<String>", cl);
        assertThatThrownBy(() -> type.typeArg(1))
                .isInstanceOf(IndexOutOfBoundsException.class);
    }

    @Test
    void typeArgNegativeIndexThrows() {
        ReifiedType type = ReifiedType.parse("(String, Integer)", cl);
        assertThatThrownBy(() -> type.typeArg(-1))
                .isInstanceOf(IndexOutOfBoundsException.class);
    }

    // --- Primitive types in signature keys ---

    @Test
    void parsePrimitiveInt() {
        ReifiedType type = ReifiedType.parse("int", cl);
        assertThat(type.rawType()).isEqualTo(int.class);
    }

    @Test
    void parsePrimitiveDouble() {
        ReifiedType type = ReifiedType.parse("double", cl);
        assertThat(type.rawType()).isEqualTo(double.class);
    }

    @Test
    void parseTupleWithPrimitive() {
        ReifiedType type = ReifiedType.parse("(String, int)", cl);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(int.class);
    }

    // --- Error cases ---

    @Test
    void parseEmptyStringThrows() {
        assertThatThrownBy(() -> ReifiedType.parse("", cl))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parseNullThrows() {
        assertThatThrownBy(() -> ReifiedType.parse(null, cl))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parseUnresolvableTypeThrows() {
        assertThatThrownBy(() -> ReifiedType.parse("NoSuchType", cl))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- toString ---

    @Test
    void toStringMatchesSignatureKey() {
        ReifiedType type = ReifiedType.parse("Map<String, List<Integer>>", cl);
        assertThat(type.toString()).isEqualTo("Map<String, List<Integer>>");
    }

    @Test
    void toStringForTuple() {
        ReifiedType type = ReifiedType.parse("(String, Integer)", cl);
        assertThat(type.toString()).isEqualTo("(String, Integer)");
    }

    // --- Equals and hashCode ---

    @Test
    void equalReifiedTypesFromSameKey() {
        ReifiedType a = ReifiedType.parse("Map<String, Integer>", cl);
        ReifiedType b = ReifiedType.parse("Map<String, Integer>", cl);
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void differentKeysNotEqual() {
        ReifiedType a = ReifiedType.parse("List<String>", cl);
        ReifiedType b = ReifiedType.parse("List<Integer>", cl);
        assertThat(a).isNotEqualTo(b);
    }
}
