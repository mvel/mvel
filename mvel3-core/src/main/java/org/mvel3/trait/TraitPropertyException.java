package org.mvel3.trait;

public class TraitPropertyException extends RuntimeException {

    private final String propertyName;
    private final String typeName;
    private final Object target;

    public TraitPropertyException(String propertyName, String typeName, Object target) {
        super("Property '" + propertyName + "' not found on type '" + typeName + "'");
        this.propertyName = propertyName;
        this.typeName = typeName;
        this.target = target;
    }

    public String propertyName() {
        return propertyName;
    }

    public String typeName() {
        return typeName;
    }

    public Object target() {
        return target;
    }
}
