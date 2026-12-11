package org.mvel3.transpiler;

import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.type.UnknownType;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.transpiler.context.TranspilerContext;

import java.util.Optional;
import java.util.Set;

public class PrimitiveArrayMethodRewriter {

    private static final Set<String> TRANSFORM_METHODS = Set.of("filter", "map", "sorted", "distinct");
    private static final Set<String> SCALAR_TERMINAL_METHODS = Set.of("sum", "count", "reduce");
    private static final Set<String> OPTIONAL_TERMINAL_METHODS = Set.of("min", "max", "average");
    private static final Set<String> PREDICATE_METHODS = Set.of("anyMatch", "allMatch", "noneMatch");
    private static final Set<String> VOID_METHODS = Set.of("forEach");

    public static Optional<Expression> tryRewrite(MethodCallExpr methodCall, Expression scope,
                                                   ResolvedType scopeType, TranspilerContext context) {
        if (!scopeType.isArray()) {
            return Optional.empty();
        }
        ResolvedType componentType = scopeType.asArrayType().getComponentType();
        if (!componentType.isPrimitive()) {
            return Optional.empty();
        }
        if (componentType.asPrimitive() == ResolvedPrimitiveType.BOOLEAN) {
            return Optional.empty();
        }

        String methodName = methodCall.getNameAsString();
        if (!isRecognizedMethod(methodName)) {
            return Optional.empty();
        }

        Expression streamExpr = wrapInStream(scope.clone(), componentType.asPrimitive());
        MethodCallExpr streamCall = new MethodCallExpr(streamExpr, methodName);
        methodCall.getArguments().forEach(arg -> streamCall.addArgument(arg.clone()));

        if (TRANSFORM_METHODS.contains(methodName)) {
            MethodCallExpr toArray = new MethodCallExpr(streamCall, "toArray");
            addStreamImport(context);
            return Optional.of(toArray);
        } else if (OPTIONAL_TERMINAL_METHODS.contains(methodName)) {
            MethodCallExpr unwrap = new MethodCallExpr(streamCall, "orElseThrow");
            addStreamImport(context);
            return Optional.of(unwrap);
        } else {
            addStreamImport(context);
            return Optional.of(streamCall);
        }
    }

    public static Expression chainOnStream(MethodCallExpr methodCall, Expression scope) {
        String     methodName = methodCall.getNameAsString();
        Expression streamExpr = unwrapTerminal(scope);

        MethodCallExpr streamCall = new MethodCallExpr(streamExpr.clone(), methodName);
        methodCall.getArguments().forEach(arg -> streamCall.addArgument(arg.clone()));

        if (TRANSFORM_METHODS.contains(methodName)) {
            return new MethodCallExpr(streamCall, "toArray");
        } else if (OPTIONAL_TERMINAL_METHODS.contains(methodName)) {
            return new MethodCallExpr(streamCall, "orElseThrow");
        } else {
            return streamCall;
        }
    }


    static boolean isRecognizedMethod(String name) {
        return TRANSFORM_METHODS.contains(name)
                || SCALAR_TERMINAL_METHODS.contains(name)
                || OPTIONAL_TERMINAL_METHODS.contains(name)
                || PREDICATE_METHODS.contains(name)
                || VOID_METHODS.contains(name);
    }

    static boolean isStreamExpression(Expression expr) {
        if (!(expr instanceof MethodCallExpr mce)) {return false;}
        String name = mce.getNameAsString();
        if (name.equals("toArray") || name.equals("orElseThrow")) {
            return mce.getScope().isPresent() && isStreamExpression(mce.getScope().get());
        }
        if (isRecognizedMethod(name) || name.equals("mapToDouble")) {
            return mce.getScope().isPresent() && isStreamExpression(mce.getScope().get());
        }
        return isGeneratedStreamRoot(mce);
    }

    private static boolean isGeneratedStreamRoot(MethodCallExpr mce) {
        if (mce == null) {return false;}
        String name = mce.getNameAsString();
        if (name.equals("stream") && mce.getScope().isPresent()) {
            Expression scope = mce.getScope().get();
            return scope instanceof NameExpr ne && ne.getNameAsString().equals("java.util.Arrays");
        }
        if (name.equals("range") && mce.getScope().isPresent()) {
            Expression scope = mce.getScope().get();
            return scope instanceof NameExpr ne && ne.getNameAsString().equals("java.util.stream.IntStream");
        }
        if ((name.equals("map") || name.equals("mapToDouble")) && mce.getScope().isPresent()
            && mce.getScope().get() instanceof MethodCallExpr inner) {
            return isGeneratedStreamRoot(inner);
        }
        return false;
    }

    static Expression unwrapTerminal(Expression expr) {
        if (expr instanceof MethodCallExpr mce) {
            String name = mce.getNameAsString();
            if ((name.equals("toArray") || name.equals("orElseThrow")) && mce.getScope().isPresent()) {
                return mce.getScope().get();
            }
        }
        return expr;
    }

    static Expression wrapInStream(Expression arrayExpr, ResolvedPrimitiveType primitiveType) {
        return switch (primitiveType) {
            case INT, LONG, DOUBLE ->
                    new MethodCallExpr(new NameExpr("java.util.Arrays"), "stream",
                            new NodeList<>(arrayExpr));
            case BYTE, SHORT, CHAR -> wrapViaIntStreamRange(arrayExpr, "map");
            case FLOAT -> wrapViaIntStreamRange(arrayExpr, "mapToDouble");
            default ->
                    throw new IllegalArgumentException("Unsupported primitive array type: " + primitiveType);
        };
    }

    private static Expression wrapViaIntStreamRange(Expression arrayExpr, String mapMethod) {
        FieldAccessExpr lengthField = new FieldAccessExpr(arrayExpr.clone(), "length");
        MethodCallExpr range = new MethodCallExpr(new NameExpr("java.util.stream.IntStream"), "range",
                new NodeList<>(new IntegerLiteralExpr("0"), lengthField));
        LambdaExpr lambda = new LambdaExpr(
                new Parameter(new UnknownType(), "i__"),
                new ArrayAccessExpr(arrayExpr.clone(), new NameExpr("i__")));
        lambda.setEnclosingParameters(false);
        return new MethodCallExpr(range, mapMethod, new NodeList<>(lambda));
    }

    private static void addStreamImport(TranspilerContext context) {
        if (context.getUnit() != null) {
            context.getUnit().addImport("java.util.Arrays");
        }
    }
}
