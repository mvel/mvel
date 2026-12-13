package org.mvel3.transpiler;

import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.TypeExpr;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.transpiler.context.TranspilerContext;

import java.util.Optional;
import java.util.Set;

public class ObjectArrayMethodRewriter {

    private static final Set<String> TRANSFORM_METHODS = Set.of("filter", "sorted", "distinct");
    private static final Set<String> SCALAR_TERMINAL_METHODS = Set.of("count", "reduce");
    private static final Set<String> COMPARATOR_TERMINAL_METHODS = Set.of("min", "max");
    private static final Set<String> PREDICATE_METHODS = Set.of("anyMatch", "allMatch", "noneMatch");
    private static final Set<String> VOID_METHODS = Set.of("forEach");

    public static Optional<Expression> tryRewrite(MethodCallExpr methodCall, Expression scope,
                                                   ResolvedType scopeType, TranspilerContext context) {
        if (!scopeType.isArray()) {
            return Optional.empty();
        }
        ResolvedType componentType = scopeType.asArrayType().getComponentType();
        if (componentType.isPrimitive()) {
            return Optional.empty();
        }

        String methodName = methodCall.getNameAsString();
        if (!isRecognizedMethod(methodName)) {
            return Optional.empty();
        }

        Expression streamExpr = new MethodCallExpr(new NameExpr("java.util.Arrays"), "stream",
                new NodeList<>(scope.clone()));

        MethodCallExpr streamCall = new MethodCallExpr(streamExpr, methodName);
        methodCall.getArguments().forEach(arg -> streamCall.addArgument(arg.clone()));

        addStreamImport(context);

        if (TRANSFORM_METHODS.contains(methodName)) {
            return Optional.of(appendTypedToArray(streamCall, componentType));
        } else if (COMPARATOR_TERMINAL_METHODS.contains(methodName)) {
            if (methodCall.getArguments().isEmpty()) {
                streamCall.addArgument(new MethodCallExpr(
                        new NameExpr("java.util.Comparator"), "naturalOrder"));
            }
            return Optional.of(new MethodCallExpr(streamCall, "orElseThrow"));
        } else {
            return Optional.of(streamCall);
        }
    }

    public static Expression chainOnStream(MethodCallExpr methodCall, Expression scope,
                                            ResolvedType componentType) {
        String methodName = methodCall.getNameAsString();
        Expression streamExpr = PrimitiveArrayMethodRewriter.unwrapTerminal(scope);

        MethodCallExpr streamCall = new MethodCallExpr(streamExpr.clone(), methodName);
        methodCall.getArguments().forEach(arg -> streamCall.addArgument(arg.clone()));

        if (TRANSFORM_METHODS.contains(methodName)) {
            return appendTypedToArray(streamCall, componentType);
        } else if (COMPARATOR_TERMINAL_METHODS.contains(methodName)) {
            if (methodCall.getArguments().isEmpty()) {
                streamCall.addArgument(new MethodCallExpr(
                        new NameExpr("java.util.Comparator"), "naturalOrder"));
            }
            return new MethodCallExpr(streamCall, "orElseThrow");
        } else {
            return streamCall;
        }
    }

    static boolean isRecognizedMethod(String name) {
        return TRANSFORM_METHODS.contains(name)
                || SCALAR_TERMINAL_METHODS.contains(name)
                || COMPARATOR_TERMINAL_METHODS.contains(name)
                || PREDICATE_METHODS.contains(name)
                || VOID_METHODS.contains(name);
    }

    static boolean isObjectArrayStream(Expression expr) {
        if (!(expr instanceof MethodCallExpr mce)) {
            return false;
        }
        String name = mce.getNameAsString();
        if (name.equals("toArray") && mce.getArguments().size() == 1 && mce.getScope().isPresent()) {
            return isObjectArrayStream(mce.getScope().get());
        }
        if (name.equals("orElseThrow") && mce.getScope().isPresent()) {
            return isObjectArrayStream(mce.getScope().get());
        }
        if (isRecognizedMethod(name) && mce.getScope().isPresent()) {
            return isObjectArrayStream(mce.getScope().get());
        }
        return isGeneratedStreamRoot(mce);
    }

    public static ResolvedType resolveStreamRootArrayType(Expression expr, TranspilerContext context) {
        Expression root = findStreamRoot(expr);
        if (root instanceof MethodCallExpr mce && mce.getNameAsString().equals("stream")
            && !mce.getArguments().isEmpty()) {
            try {
                return mce.getArgument(0).calculateResolvedType();
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    private static Expression findStreamRoot(Expression expr) {
        if (!(expr instanceof MethodCallExpr mce) || mce.getScope().isEmpty()) {
            return expr;
        }
        String name = mce.getNameAsString();
        if (name.equals("stream") && mce.getScope().get() instanceof NameExpr ne
            && ne.getNameAsString().equals("java.util.Arrays")) {
            return mce;
        }
        return findStreamRoot(mce.getScope().get());
    }


    private static boolean isGeneratedStreamRoot(MethodCallExpr mce) {
        if (mce == null || !mce.getNameAsString().equals("stream") || mce.getScope().isEmpty()) {
            return false;
        }
        return mce.getScope().get() instanceof NameExpr ne
                && ne.getNameAsString().equals("java.util.Arrays");
    }

    private static Expression appendTypedToArray(Expression streamCall, ResolvedType componentType) {
        String typeName = componentType.describe();
        if (typeName.startsWith("java.lang.")) {
            typeName = typeName.substring("java.lang.".length());
        }
        Type arrayType = new ArrayType(new ClassOrInterfaceType(null, typeName));
        MethodReferenceExpr arrayConstructor = new MethodReferenceExpr(
                new TypeExpr(arrayType), null, "new");
        return new MethodCallExpr(streamCall, "toArray", new NodeList<>(arrayConstructor));
    }

    private static void addStreamImport(TranspilerContext context) {
        if (context.getUnit() != null) {
            context.getUnit().addImport("java.util.Arrays");
        }
    }
}
