package org.mvel3.shadow;

import org.mvel3.util.ScalarTypeInfo;

import java.util.BitSet;

public class SingleDimShadow implements Shadow {
    private final ShadowSchema schema;
    private final Object storage;
    private final BitSet setFlags;

    public SingleDimShadow(ShadowSchema schema) {
        this.schema = schema;
        ScalarTypeInfo info = schema.scalarInfo(0);
        if (info != null) {
            this.storage = switch (info.lane()) {
                case DOUBLE -> new double[schema.propertyCount()];
                case LONG -> new long[schema.propertyCount()];
                case BOOLEAN -> new boolean[schema.propertyCount()];
            };
            this.setFlags = new BitSet(schema.propertyCount());
        } else {
            this.storage = new Object[schema.propertyCount()];
            this.setFlags = null;
        }
    }

    @Override
    public ShadowSchema schema() { return schema; }

    @Override
    public Object get(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        ScalarTypeInfo info = schema.scalarInfo(0);
        if (info != null) {
            if (!setFlags.get(propIdx)) return null;
            return switch (info.lane()) {
                case DOUBLE -> info.reconstructDouble(((double[]) storage)[propIdx]);
                case LONG -> info.reconstructLong(((long[]) storage)[propIdx]);
                case BOOLEAN -> info.reconstructBoolean(((boolean[]) storage)[propIdx]);
            };
        }
        return ((Object[]) storage)[propIdx];
    }

    @Override
    public void set(int dimIdx, int propIdx, Object value) {
        assert dimIdx == 0;
        ScalarTypeInfo info = schema.scalarInfo(0);
        if (info != null) {
            switch (info.lane()) {
                case DOUBLE -> ((double[]) storage)[propIdx] = info.extractDouble(value);
                case LONG -> ((long[]) storage)[propIdx] = info.extractLong(value);
                case BOOLEAN -> ((boolean[]) storage)[propIdx] = info.extractBoolean(value);
            }
            setFlags.set(propIdx);
        } else {
            ((Object[]) storage)[propIdx] = value;
        }
    }

    @Override
    public double getScalarDouble(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        if (setFlags != null && !setFlags.get(propIdx)) {
            throw new IllegalStateException(
                    "Shadow property " + schema.propertyName(propIdx) +
                    "#" + schema.dimensionTag(0) + " has not been set");
        }
        return ((double[]) storage)[propIdx];
    }

    @Override
    public void setScalarDouble(int dimIdx, int propIdx, double value) {
        assert dimIdx == 0;
        ((double[]) storage)[propIdx] = value;
        setFlags.set(propIdx);
    }

    @Override
    public long getScalarLong(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        if (setFlags != null && !setFlags.get(propIdx)) {
            throw new IllegalStateException(
                    "Shadow property " + schema.propertyName(propIdx) +
                    "#" + schema.dimensionTag(0) + " has not been set");
        }
        return ((long[]) storage)[propIdx];
    }

    @Override
    public void setScalarLong(int dimIdx, int propIdx, long value) {
        assert dimIdx == 0;
        ((long[]) storage)[propIdx] = value;
        setFlags.set(propIdx);
    }

    @Override
    public boolean getScalarBoolean(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        if (setFlags != null && !setFlags.get(propIdx)) {
            throw new IllegalStateException(
                    "Shadow property " + schema.propertyName(propIdx) +
                    "#" + schema.dimensionTag(0) + " has not been set");
        }
        return ((boolean[]) storage)[propIdx];
    }

    @Override
    public void setScalarBoolean(int dimIdx, int propIdx, boolean value) {
        assert dimIdx == 0;
        ((boolean[]) storage)[propIdx] = value;
        setFlags.set(propIdx);
    }

    @Override
    public boolean isSet(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        if (setFlags == null) {
            return ((Object[]) storage)[propIdx] != null;
        }
        return setFlags.get(propIdx);
    }
}
