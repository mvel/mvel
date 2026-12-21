package org.mvel3.shadow;

import org.mvel3.util.ScalarTypeInfo;

import java.util.BitSet;

public class MultiDimShadow implements Shadow {
    private final ShadowSchema schema;
    private final Object[] storage;
    private final BitSet[] setFlags;

    public MultiDimShadow(ShadowSchema schema) {
        this.schema = schema;
        int dims = schema.dimensionCount();
        this.storage = new Object[dims];
        this.setFlags = new BitSet[dims];
        for (int i = 0; i < dims; i++) {
            ScalarTypeInfo info = schema.scalarInfo(i);
            if (info != null) {
                storage[i] = switch (info.lane()) {
                    case DOUBLE -> new double[schema.propertyCount()];
                    case LONG -> new long[schema.propertyCount()];
                    case BOOLEAN -> new boolean[schema.propertyCount()];
                };
                setFlags[i] = new BitSet(schema.propertyCount());
            } else {
                storage[i] = new Object[schema.propertyCount()];
                setFlags[i] = null;
            }
        }
    }

    @Override
    public ShadowSchema schema() { return schema; }

    @Override
    public Object get(int dimIdx, int propIdx) {
        ScalarTypeInfo info = schema.scalarInfo(dimIdx);
        if (info != null) {
            if (!setFlags[dimIdx].get(propIdx)) return null;
            return switch (info.lane()) {
                case DOUBLE -> info.reconstructDouble(((double[]) storage[dimIdx])[propIdx]);
                case LONG -> info.reconstructLong(((long[]) storage[dimIdx])[propIdx]);
                case BOOLEAN -> info.reconstructBoolean(((boolean[]) storage[dimIdx])[propIdx]);
            };
        }
        return ((Object[]) storage[dimIdx])[propIdx];
    }

    @Override
    public void set(int dimIdx, int propIdx, Object value) {
        ScalarTypeInfo info = schema.scalarInfo(dimIdx);
        if (info != null) {
            switch (info.lane()) {
                case DOUBLE -> ((double[]) storage[dimIdx])[propIdx] = info.extractDouble(value);
                case LONG -> ((long[]) storage[dimIdx])[propIdx] = info.extractLong(value);
                case BOOLEAN -> ((boolean[]) storage[dimIdx])[propIdx] = info.extractBoolean(value);
            }
            setFlags[dimIdx].set(propIdx);
        } else {
            ((Object[]) storage[dimIdx])[propIdx] = value;
        }
    }

    @Override
    public double getScalarDouble(int dimIdx, int propIdx) {
        if (setFlags[dimIdx] != null && !setFlags[dimIdx].get(propIdx)) {
            throw new IllegalStateException(
                    "Shadow property " + schema.propertyName(propIdx) +
                    "#" + schema.dimensionTag(dimIdx) + " has not been set");
        }
        return ((double[]) storage[dimIdx])[propIdx];
    }

    @Override
    public void setScalarDouble(int dimIdx, int propIdx, double value) {
        ((double[]) storage[dimIdx])[propIdx] = value;
        setFlags[dimIdx].set(propIdx);
    }

    @Override
    public long getScalarLong(int dimIdx, int propIdx) {
        if (setFlags[dimIdx] != null && !setFlags[dimIdx].get(propIdx)) {
            throw new IllegalStateException(
                    "Shadow property " + schema.propertyName(propIdx) +
                    "#" + schema.dimensionTag(dimIdx) + " has not been set");
        }
        return ((long[]) storage[dimIdx])[propIdx];
    }

    @Override
    public void setScalarLong(int dimIdx, int propIdx, long value) {
        ((long[]) storage[dimIdx])[propIdx] = value;
        setFlags[dimIdx].set(propIdx);
    }

    @Override
    public boolean getScalarBoolean(int dimIdx, int propIdx) {
        if (setFlags[dimIdx] != null && !setFlags[dimIdx].get(propIdx)) {
            throw new IllegalStateException(
                    "Shadow property " + schema.propertyName(propIdx) +
                    "#" + schema.dimensionTag(dimIdx) + " has not been set");
        }
        return ((boolean[]) storage[dimIdx])[propIdx];
    }

    @Override
    public void setScalarBoolean(int dimIdx, int propIdx, boolean value) {
        ((boolean[]) storage[dimIdx])[propIdx] = value;
        setFlags[dimIdx].set(propIdx);
    }

    @Override
    public boolean isSet(int dimIdx, int propIdx) {
        if (setFlags[dimIdx] == null) {
            return ((Object[]) storage[dimIdx])[propIdx] != null;
        }
        return setFlags[dimIdx].get(propIdx);
    }
}
