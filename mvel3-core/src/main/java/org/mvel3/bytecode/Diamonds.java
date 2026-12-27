package org.mvel3.bytecode;

import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;

import java.util.List;

/**
 * Writes out the type arguments that {@code <>} stands for: {@code new Pair<>("bolts", 12)} becomes
 * {@code new Pair<String, Integer>("bolts", 12)}. The symbol solver does not infer them, and without them
 * everything that comes out of the pair is an Object.
 *
 * <p>For an anonymous class they are only filled in from the variable that it is the initial value of.
 *
 * <p>Otherwise only the plain case is done, where each type parameter is the type of one constructor argument and
 * nothing around the expression has a say (JLS 18.5.2): the initial value of a {@code var}, what a method is
 * called on or a field is read from, and an argument that a method takes as it is. Everything else keeps its
 * diamond.
 */
final class Diamonds {

    private Diamonds() {
    }

    /**
     * Fills in the first diamond that can be. Only one at a time, because the type of a later one may depend
     * on it, and the solver would answer with what it knew before.
     *
     * @return whether there was one
     */
    static boolean fillOne(CompilationUnit unit) {
        // From the inside out: new Box<>(new Box<>(5))
        List<ObjectCreationExpr> creations = unit.findAll(ObjectCreationExpr.class, Node.TreeTraversal.POSTORDER);
        for (ObjectCreationExpr o : creations) {
            if (o.getType().isUsingDiamondOperator() && o.getAnonymousClassBody().isPresent() && fillFromVariable(o)) {
                return true;
            }
            if (o.getType().isUsingDiamondOperator() && o.getAnonymousClassBody().isEmpty() && standsAlone(o)) {
                try {
                    NodeList<Type> arguments = infer(o);
                    if (arguments != null) {
                        o.getType().setTypeArguments(arguments);
                        return true;
                    }
                } catch (RuntimeException | StackOverflowError unknown) {
                    // the diamond stays
                }
            }
        }
        return false;
    }

    /** {@code Comparator<String> c = new Comparator<>() { .. }}: here the type of the variable decides. */
    private static boolean fillFromVariable(ObjectCreationExpr o) {
        Node parent = o.getParentNode().orElse(null);
        Type type = parent instanceof VariableDeclarator ? ((VariableDeclarator) parent).getType() : null;
        if (!(type instanceof ClassOrInterfaceType) || !((ClassOrInterfaceType) type).getNameWithScope().equals(o.getType().getNameWithScope())) {
            return false;
        }
        NodeList<Type> arguments = ((ClassOrInterfaceType) type).getTypeArguments().orElse(new NodeList<>());
        if (arguments.isEmpty() || arguments.stream().anyMatch(Type::isWildcardType)) {
            return false;
        }
        NodeList<Type> copies = new NodeList<>();
        arguments.forEach(argument -> copies.add(argument.clone()));
        o.getType().setTypeArguments(copies);
        return true;
    }

    /** Whether the type of an expression depends on nothing but itself. */
    private static boolean standsAlone(Expression e) {
        Node parent = e.getParentNode().orElse(null);
        if (parent instanceof EnclosedExpr) {
            return standsAlone((Expression) parent);
        }
        if (parent instanceof VariableDeclarator) {
            Type type = ((VariableDeclarator) parent).getType();
            return type.isVarType() || type.asString().equals("var");
        }
        if (parent instanceof MethodCallExpr) {
            MethodCallExpr call = (MethodCallExpr) parent;
            return call.getScope().filter(scope -> scope == e).isPresent() || (standsAlone(call) && decidesAlone(call, e));
        }
        if (parent instanceof FieldAccessExpr) {
            return true;
        }
        if (parent instanceof ObjectCreationExpr && ((ObjectCreationExpr) parent).getType().isUsingDiamondOperator()
            && standsAlone((Expression) parent)) {
            // The parameter is a type variable that this argument alone decides, or infer gives up there.
            ObjectCreationExpr outer = (ObjectCreationExpr) parent;
            int index = -1;
            for (int i = 0; i < outer.getArguments().size(); i++) {
                index = outer.getArgument(i) == e ? i : index;
            }
            try {
                return index >= 0 && outer.resolve().getParam(index).getType().isTypeVariable();
            } catch (RuntimeException | StackOverflowError unknown) {
                return false;
            }
        }
        return false;
    }

    /** Whether the parameter an argument goes to is a type variable of the method that no other parameter mentions. */
    private static boolean decidesAlone(MethodCallExpr call, Expression argument) {
        try {
            ResolvedMethodDeclaration m = call.resolve();
            if (m.hasVariadicParameter()) {
                return false;
            }
            String variable = null;
            int mentions = 0;
            for (int i = 0; i < call.getArguments().size(); i++) {
                ResolvedType parameter = m.getParam(i).getType();
                if (call.getArgument(i) == argument && parameter.isTypeVariable() && parameter.asTypeParameter().declaredOnMethod()) {
                    variable = parameter.asTypeParameter().getName();
                }
            }
            for (int i = 0; variable != null && i < call.getArguments().size(); i++) {
                mentions += m.getParam(i).getType().describe().matches(".*\\b" + variable + "\\b.*") ? 1 : 0;
            }
            return mentions == 1;
        } catch (RuntimeException | StackOverflowError unknown) {
            return false;
        }
    }

    private static NodeList<Type> infer(ObjectCreationExpr o) {
        ResolvedConstructorDeclaration constructor = o.resolve();
        if (constructor.hasVariadicParameter() || constructor.getNumberOfParams() != o.getArguments().size()) {
            return null;
        }
        NodeList<Type> result = new NodeList<>();
        for (ResolvedTypeParameterDeclaration variable : constructor.declaringType().getTypeParameters()) {
            String inferred = null;
            for (int i = 0; i < constructor.getNumberOfParams(); i++) {
                ResolvedType parameter = constructor.getParam(i).getType();
                if (parameter.isTypeVariable() && parameter.asTypeParameter().getName().equals(variable.getName())) {
                    if (inferred != null) {
                        return null; // two arguments decide together
                    }
                    inferred = typeOf(o.getArgument(i));
                    if (inferred == null) {
                        return null;
                    }
                } else if (!parameter.isTypeVariable() && parameter.describe().matches(".*\\b" + variable.getName() + "\\b.*")) {
                    return null;
                }
            }
            if (inferred == null) {
                if (!variable.getBounds().isEmpty()) {
                    return null;
                }
                inferred = "java.lang.Object";
            }
            result.add(StaticJavaParser.parseClassOrInterfaceType(inferred));
        }
        return result;
    }

    /** The type of an argument, boxed, as source; null if it is not plain enough to be sure of. */
    private static String typeOf(Expression argument) {
        Expression e = argument;
        while (e instanceof EnclosedExpr) {
            e = ((EnclosedExpr) e).getInner();
        }
        boolean plain = e.isLiteralExpr() || e instanceof NameExpr || e instanceof MethodCallExpr || e instanceof FieldAccessExpr
                        || e instanceof BinaryExpr || e instanceof UnaryExpr || e instanceof CastExpr
                        || (e instanceof ObjectCreationExpr && !((ObjectCreationExpr) e).getType().isUsingDiamondOperator());
        if (!plain || e instanceof NullLiteralExpr) {
            return null;
        }
        ResolvedType t = e.calculateResolvedType();
        if (t.isPrimitive()) {
            return ((ResolvedPrimitiveType) t).getBoxTypeQName();
        }
        if (!t.isReferenceType() || !isPlain(t.asReferenceType())) {
            return null;
        }
        // An Object may be a type variable that the solver could not work out.
        boolean certain = !t.asReferenceType().isJavaLangObject() || e instanceof CastExpr || e instanceof ObjectCreationExpr;
        return certain ? t.describe() : null;
    }

    private static boolean isPlain(ResolvedReferenceType t) {
        List<ResolvedType> arguments = t.typeParametersValues();
        if (t.isRawType() && !arguments.isEmpty()) {
            return false;
        }
        for (ResolvedType a : arguments) {
            if (!a.isReferenceType() || !isPlain(a.asReferenceType())) {
                return false;
            }
        }
        return true;
    }
}
