package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DimensionRegistryTest {

    @Test
    void resolve_velocity() {
        DimensionRegistry registry = new DimensionRegistry(Set.of(Velocity.class));
        DimensionVector velocityVector = DimensionVector.of(Length.class)
                .divide(DimensionVector.of(Time.class));
        assertThat(registry.resolve(velocityVector)).isEqualTo(Velocity.class);
    }

    @Test
    void resolve_baseDimension_length() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        assertThat(registry.resolve(DimensionVector.of(Length.class))).isEqualTo(Length.class);
    }

    @Test
    void resolve_baseDimension_time() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        assertThat(registry.resolve(DimensionVector.of(Time.class))).isEqualTo(Time.class);
    }

    @Test
    void resolve_baseDimension_mass() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        assertThat(registry.resolve(DimensionVector.of(Mass.class))).isEqualTo(Mass.class);
    }

    @Test
    void resolve_unregistered_returnsNull() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        DimensionVector unknown = DimensionVector.of(Length.class).power(5);
        assertThat(registry.resolve(unknown)).isNull();
    }

    @Test
    void resolve_volume() {
        DimensionRegistry registry = new DimensionRegistry(Set.of(Volume.class));
        DimensionVector cubed = DimensionVector.of(Length.class).power(3);
        assertThat(registry.resolve(cubed)).isEqualTo(Volume.class);
    }

    @Test
    void collision_throwsIllegalState() {
        @DimensionDef(numerator = {Length.class}, denominator = {Time.class})
        class DuplicateVelocity implements DerivedDimension {}

        assertThatThrownBy(() ->
            new DimensionRegistry(Set.of(Velocity.class, DuplicateVelocity.class)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("collision");
    }

    @Test
    void resolve_dimensionless_returnsNull() {
        DimensionRegistry registry = new DimensionRegistry(Set.of());
        assertThat(registry.resolve(DimensionVector.DIMENSIONLESS)).isNull();
    }

    @Test
    void registry_isImmutable() {
        DimensionRegistry registry = new DimensionRegistry(Set.of(Velocity.class));
        assertThat(registry.resolve(DimensionVector.of(Length.class).divide(DimensionVector.of(Time.class))))
                .isEqualTo(Velocity.class);
    }
}
