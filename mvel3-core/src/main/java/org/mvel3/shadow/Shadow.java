package org.mvel3.shadow;

public class Shadow {
    private final ShadowSchema schema;
    private final Object[][] values;

    public Shadow(ShadowSchema schema) {
        this.schema = schema;
        this.values = new Object[schema.dimensionCount()][schema.propertyCount()];
    }

    public Object get(int dimensionIndex, int propertyIndex) {
        return values[dimensionIndex][propertyIndex];
    }

    public void set(int dimensionIndex, int propertyIndex, Object value) {
        values[dimensionIndex][propertyIndex] = value;
    }

    public ShadowSchema schema() {
        return schema;
    }
}
