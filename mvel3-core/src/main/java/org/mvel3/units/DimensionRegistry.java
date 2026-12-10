package org.mvel3.units;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.mvel3.units.temperature.Temperature;

public class DimensionRegistry {
    private final Map<DimensionVector, Class<? extends Dimension>> registry;

    public DimensionRegistry(Set<Class<?>> scannedClasses) {
        Map<DimensionVector, Class<? extends Dimension>> building = new HashMap<>();

        registerBase(building, Length.class);
        registerBase(building, Time.class);
        registerBase(building, Mass.class);
        registerBase(building, Temperature.class);
        registerBase(building, org.mvel3.units.currency.Currency.class);

        for (Class<?> cls : scannedClasses) {
            DimensionDef def = cls.getAnnotation(DimensionDef.class);
            if (def != null) {
                DimensionVector vector = DimensionVector.forDimension(
                        cls.asSubclass(Dimension.class));
                Class<? extends Dimension> existing = building.get(vector);
                if (existing != null) {
                    throw new IllegalStateException(
                        "Dimension vector collision: " + cls.getName()
                        + " and " + existing.getName()
                        + " both map to " + vector);
                }
                building.put(vector, cls.asSubclass(Dimension.class));
            }
        }

        this.registry = Map.copyOf(building);
    }

    private void registerBase(Map<DimensionVector, Class<? extends Dimension>> map,
                              Class<? extends Dimension> dim) {
        map.put(DimensionVector.of(dim), dim);
    }

    public Class<? extends Dimension> resolve(DimensionVector vector) {
        return registry.get(vector);
    }
}
