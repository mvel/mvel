package org.mvel3.internal;

import org.junit.jupiter.api.Test;
import org.mvel3.test.res.Foo;
import org.mvel3.interpreter.MapPropertyResolver;
import org.mvel3.interpreter.ReflectivePropertyResolver;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyResolverTest {

    @Test
    void mapPropertyResolverResolvesMapEntries() {
        var resolver = new MapPropertyResolver();
        Map<String, Object> map = Map.of("x", 42, "name", "hello");
        assertThat(resolver.canResolve(map, "x")).isTrue();
        assertThat(resolver.resolve(map, "x")).isEqualTo(42);
        assertThat(resolver.canResolve(map, "missing")).isFalse();
        assertThat(resolver.canResolve("not a map", "x")).isFalse();
    }

    @Test
    void reflectivePropertyResolverResolvesGetters() {
        var resolver = new ReflectivePropertyResolver();
        var foo = new Foo();
        foo.setName("test");
        assertThat(resolver.canResolve(foo, "name")).isTrue();
        assertThat(resolver.resolve(foo, "name")).isEqualTo("test");
    }

    @Test
    void reflectivePropertyResolverResolvesBooleanIsGetters() {
        var resolver = new ReflectivePropertyResolver();
        var foo = new Foo();
        assertThat(resolver.resolve(foo, "boolTest")).isEqualTo(true);
    }

    @Test
    void reflectivePropertyResolverResolvesPublicFields() {
        var resolver = new ReflectivePropertyResolver();
        var foo = new Foo();
        foo.register = "fieldValue";
        assertThat(resolver.resolve(foo, "register")).isEqualTo("fieldValue");
    }

    @Test
    void reflectivePropertyResolverReturnsNullTargetAsFalse() {
        var resolver = new ReflectivePropertyResolver();
        assertThat(resolver.canResolve(null, "name")).isFalse();
    }
}
