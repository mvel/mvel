package org.mvel3.operator;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OperatorRegistry {

    private final Map<String, OperatorDescriptor> crispOperators = new HashMap<>();
    private final Map<String, OperatorDescriptor> imperfectOperators = new HashMap<>();
    private final Map<String, Object> managedInstances = new HashMap<>();

    public void register(Class<?> operatorClass) {
        InfixOperator annotation = operatorClass.getAnnotation(InfixOperator.class);
        if (annotation == null) {
            throw new IllegalArgumentException(
                    "Class " + operatorClass.getName() + " is not annotated with @InfixOperator");
        }

        String operatorName = annotation.value();
        boolean imperfect = annotation.imperfect();
        Lifecycle lifecycle = annotation.lifecycle();

        Method operatorMethod = findOperatorMethod(operatorClass);
        boolean isStatic = Modifier.isStatic(operatorMethod.getModifiers());

        Annotation[][] paramAnnotations = operatorMethod.getParameterAnnotations();
        int leftIndex = -1;
        int rightIndex = -1;
        List<Integer> argIndices = new ArrayList<>();

        for (int i = 0; i < paramAnnotations.length; i++) {
            for (Annotation ann : paramAnnotations[i]) {
                if (ann instanceof Left) {
                    if (leftIndex >= 0) {
                        throw new IllegalArgumentException(
                                "Multiple @Left parameters in " + operatorClass.getName() + "." + operatorMethod.getName());
                    }
                    leftIndex = i;
                } else if (ann instanceof Right) {
                    if (rightIndex >= 0) {
                        throw new IllegalArgumentException(
                                "Multiple @Right parameters in " + operatorClass.getName() + "." + operatorMethod.getName());
                    }
                    rightIndex = i;
                } else if (ann instanceof Arg) {
                    argIndices.add(i);
                }
            }
        }

        if (leftIndex < 0) {
            throw new IllegalArgumentException(
                    "No @Left parameter found in " + operatorClass.getName() + "." + operatorMethod.getName());
        }
        if (rightIndex < 0) {
            throw new IllegalArgumentException(
                    "No @Right parameter found in " + operatorClass.getName() + "." + operatorMethod.getName());
        }

        int[] constructorArgIndices = new int[0];
        if (!isStatic && argIndices.isEmpty()) {
            constructorArgIndices = scanConstructorArgs(operatorClass);
        }

        OperatorDescriptor descriptor = new OperatorDescriptor(
                operatorName, operatorClass, operatorMethod,
                leftIndex, rightIndex,
                argIndices.stream().mapToInt(Integer::intValue).toArray(),
                constructorArgIndices,
                isStatic, lifecycle, imperfect);

        Map<String, OperatorDescriptor> target = imperfect ? imperfectOperators : crispOperators;
        if (target.containsKey(operatorName)) {
            throw new IllegalArgumentException(
                    "Duplicate " + (imperfect ? "imperfect " : "") + "operator '" + operatorName
                    + "': already registered by " + target.get(operatorName).declaringClass().getName());
        }
        target.put(operatorName, descriptor);
    }

    public OperatorDescriptor get(String operatorName) {
        return crispOperators.get(operatorName);
    }

    public OperatorDescriptor getImperfect(String operatorName) {
        return imperfectOperators.get(operatorName);
    }

    public void registerInstance(String operatorName, Object instance) {
        managedInstances.put(operatorName, instance);
    }

    public Object getInstance(String operatorName) {
        return managedInstances.get(operatorName);
    }

    public boolean hasManagedOperators() {
        return crispOperators.values().stream().anyMatch(d -> d.lifecycle() == Lifecycle.MANAGED)
               || imperfectOperators.values().stream().anyMatch(d -> d.lifecycle() == Lifecycle.MANAGED);
    }

    public java.util.Collection<OperatorDescriptor> allDescriptors() {
        List<OperatorDescriptor> all = new ArrayList<>(crispOperators.values());
        all.addAll(imperfectOperators.values());
        return all;
    }

    public boolean isEmpty() {
        return crispOperators.isEmpty() && imperfectOperators.isEmpty();
    }

    private int[] scanConstructorArgs(Class<?> operatorClass) {
        for (Constructor<?> ctor : operatorClass.getDeclaredConstructors()) {
            if (!Modifier.isPublic(ctor.getModifiers())) continue;
            Annotation[][] paramAnnotations = ctor.getParameterAnnotations();
            List<Integer> argIndices = new ArrayList<>();
            for (int i = 0; i < paramAnnotations.length; i++) {
                for (Annotation ann : paramAnnotations[i]) {
                    if (ann instanceof Arg) {
                        argIndices.add(i);
                    }
                }
            }
            if (!argIndices.isEmpty()) {
                return argIndices.stream().mapToInt(Integer::intValue).toArray();
            }
        }
        return new int[0];
    }

    private Method findOperatorMethod(Class<?> operatorClass) {
        Method found = null;
        for (Method method : operatorClass.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers())) {
                continue;
            }
            Annotation[][] paramAnnotations = method.getParameterAnnotations();
            boolean hasLeft = false;
            boolean hasRight = false;
            for (Annotation[] annotations : paramAnnotations) {
                for (Annotation ann : annotations) {
                    if (ann instanceof Left) hasLeft = true;
                    if (ann instanceof Right) hasRight = true;
                }
            }
            if (hasLeft && hasRight) {
                if (found != null) {
                    throw new IllegalArgumentException(
                            "Multiple methods with @Left/@Right in " + operatorClass.getName()
                            + ": " + found.getName() + " and " + method.getName());
                }
                found = method;
            }
        }
        if (found == null) {
            throw new IllegalArgumentException(
                    "No public method with @Left and @Right parameters in " + operatorClass.getName());
        }
        return found;
    }
}
