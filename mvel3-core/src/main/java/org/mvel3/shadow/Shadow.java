package org.mvel3.shadow;

public interface Shadow {

    ShadowSchema schema();

    Object get(int dimIdx, int propIdx);
    void set(int dimIdx, int propIdx, Object value);

    double getScalarDouble(int dimIdx, int propIdx);
    void setScalarDouble(int dimIdx, int propIdx, double value);

    long getScalarLong(int dimIdx, int propIdx);
    void setScalarLong(int dimIdx, int propIdx, long value);

    boolean getScalarBoolean(int dimIdx, int propIdx);
    void setScalarBoolean(int dimIdx, int propIdx, boolean value);

    boolean isSet(int dimIdx, int propIdx);

    static Shadow create(ShadowSchema schema) {
        return schema.dimensionCount() == 1
                ? new SingleDimShadow(schema)
                : new MultiDimShadow(schema);
    }
}
