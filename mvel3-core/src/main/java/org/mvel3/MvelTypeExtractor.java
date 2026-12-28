package org.mvel3;

import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedParameterDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.model.typesystem.LazyType;
import com.github.javaparser.resolution.model.typesystem.ReferenceTypeImpl;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.resolution.types.ResolvedVoidType;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import com.github.javaparser.symbolsolver.javaparsermodel.TypeExtractor;
import org.mvel3.parser.ast.expr.BareSuffixExpr;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.CompactWithExpression;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.DrlxExpression;
import org.mvel3.parser.ast.expr.FullyQualifiedInlineCastExpr;
import org.mvel3.parser.ast.expr.HalfBinaryExpr;
import org.mvel3.parser.ast.expr.HalfPointFreeExpr;
import org.mvel3.parser.ast.expr.HashTagExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.InlineCastExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
import org.mvel3.parser.ast.expr.ModifyStatement;
import org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr;
import org.mvel3.parser.ast.expr.NullSafeMethodCallExpr;
import org.mvel3.parser.ast.expr.OOPathChunk;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.PointFreeExpr;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;
import org.mvel3.parser.ast.expr.WithStatement;
import org.mvel3.transpiler.CoerceRewriter;

import java.util.List;
import java.util.Optional;

public class MvelTypeExtractor extends TypeExtractor {
    @Override
    public <N extends com.github.javaparser.ast.Node> ResolvedType visitExtensionNode(N n, Boolean solveLambdas) {
        if (n instanceof InlineCastExpr) {return visit((InlineCastExpr) n, solveLambdas);}
        if (n instanceof FullyQualifiedInlineCastExpr) {return visit((FullyQualifiedInlineCastExpr) n, solveLambdas);}
        if (n instanceof HalfBinaryExpr) {return visit((HalfBinaryExpr) n, solveLambdas);}
        if (n instanceof HalfPointFreeExpr) {return visit((HalfPointFreeExpr) n, solveLambdas);}
        if (n instanceof PointFreeExpr) {return visit((PointFreeExpr) n, solveLambdas);}
        if (n instanceof ListCreationLiteralExpression) {return visit((ListCreationLiteralExpression) n, solveLambdas);}
        if (n instanceof ListCreationLiteralExpressionElement) {
            return visit((ListCreationLiteralExpressionElement) n, solveLambdas);
        }
        if (n instanceof MapCreationLiteralExpression) {return visit((MapCreationLiteralExpression) n, solveLambdas);}
        if (n instanceof MapCreationLiteralExpressionKeyValuePair) {
            return visit((MapCreationLiteralExpressionKeyValuePair) n, solveLambdas);
        }
        if (n instanceof NullSafeFieldAccessExpr) {return visit((NullSafeFieldAccessExpr) n, solveLambdas);}
        if (n instanceof NullSafeMethodCallExpr) {return visit((NullSafeMethodCallExpr) n, solveLambdas);}
        if (n instanceof OOPathExpr) {return visit((OOPathExpr) n, solveLambdas);}
        if (n instanceof OOPathChunk) {return visit((OOPathChunk) n, solveLambdas);}
        if (n instanceof RuleDeclaration) {return visit((RuleDeclaration) n, solveLambdas);}
        if (n instanceof RuleBody) {return visit((RuleBody) n, solveLambdas);}
        if (n instanceof RulePattern) {return visit((RulePattern) n, solveLambdas);}
        if (n instanceof RuleJoinedPatterns) {return visit((RuleJoinedPatterns) n, solveLambdas);}
        if (n instanceof RuleConsequence) {return visit((RuleConsequence) n, solveLambdas);}

        if (n instanceof ModifyStatement) {return visit((ModifyStatement) n, solveLambdas);}
        if (n instanceof WithStatement) {return visit((WithStatement) n, solveLambdas);}
        if (n instanceof CompactWithExpression) {return visit((CompactWithExpression) n, solveLambdas);}
        if (n instanceof BigIntegerLiteralExpr) {return visit((BigIntegerLiteralExpr) n, solveLambdas);}
        if (n instanceof BigDecimalLiteralExpr) {return visit((BigDecimalLiteralExpr) n, solveLambdas);}
        if (n instanceof DrlNameExpr) {return visit((DrlNameExpr) n, solveLambdas);}
        if (n instanceof DrlxExpression) {return visit((DrlxExpression) n, solveLambdas);}
        if (n instanceof InfixOperatorExpr) {return visit((InfixOperatorExpr) n, solveLambdas);}
        if (n instanceof BareSuffixExpr) {return visit((BareSuffixExpr) n, solveLambdas);}
        if (n instanceof HashTagExpr) {return visit((HashTagExpr) n, solveLambdas);}
        return super.visitExtensionNode(n, solveLambdas);
    }


    private final ResolvedType bigDecimalReferenceType;
    private final ResolvedType bigIntegerReferenceType;
    private final ResolvedType listReferenceType;
    private final ResolvedType mapReferenceType;
    private final ResolvedType mapEntryReferenceType;
    private final ResolvedType objectReferenceType;

    public MvelTypeExtractor(TypeSolver typeSolver, JavaParserFacade facade) {
        super(typeSolver, facade);
        bigDecimalReferenceType = new LazyType(v -> new ReferenceTypeImpl(typeSolver.solveType("java.math.BigDecimal")));
        bigIntegerReferenceType = new LazyType(v -> new ReferenceTypeImpl(typeSolver.solveType("java.math.BigInteger")));
        listReferenceType = new LazyType(v -> new ReferenceTypeImpl(typeSolver.solveType("java.util.List")));
        mapReferenceType = new LazyType(v -> new ReferenceTypeImpl(typeSolver.solveType("java.util.Map")));
        mapEntryReferenceType = new LazyType(v -> new ReferenceTypeImpl(typeSolver.solveType("java.util.Map.Entry")));
        objectReferenceType = new LazyType(v -> new ReferenceTypeImpl(typeSolver.solveType(JAVA_LANG_OBJECT)));
    }

    public ResolvedType visit(InlineCastExpr node, Boolean solveLambdas) {
        return facade.convertToUsage(node.getType());
    }

    public ResolvedType visit(FullyQualifiedInlineCastExpr node, Boolean solveLambdas) {
        return facade.convertToUsage(node.getType());
    }

    public ResolvedType visit(HalfBinaryExpr node, Boolean solveLambdas) {
        return ResolvedPrimitiveType.BOOLEAN;
    }

    public ResolvedType visit(HalfPointFreeExpr node, Boolean solveLambdas) {
        return ResolvedPrimitiveType.BOOLEAN;
    }

    public ResolvedType visit(PointFreeExpr node, Boolean solveLambdas) {
        return ResolvedPrimitiveType.BOOLEAN;
    }

    public ResolvedType visit(ListCreationLiteralExpression node, Boolean solveLambdas) {
        if (node.getExpressions().isEmpty()) {
            return listReferenceType;
        }
        ResolvedType elementType = elementTypeOf(node.getExpressions().stream().map(element -> element.accept(this, solveLambdas)).toList());
        return new ReferenceTypeImpl(typeSolver.solveType("java.util.List"), List.of(elementType));
    }

    /** Number for different numbers and Object for a mix of plain values. Else the type of the first element. */
    private ResolvedType elementTypeOf(List<ResolvedType> types) {
        java.util.Set<String> names = new java.util.HashSet<>();
        types.forEach(type -> names.add(type.isPrimitive() ? type.asPrimitive().getBoxTypeQName() : type.describe()));
        if (names.size() > 1) {
            if (types.stream().allMatch(type -> CoerceRewriter.isNumber(type) && !names.contains("java.lang.Character"))) {
                return new ReferenceTypeImpl(typeSolver.solveType("java.lang.Number"));
            }
            if (types.stream().allMatch(type -> CoerceRewriter.isNumber(type) || names.contains(type.describe())
                                                && List.of("java.lang.String", "java.lang.Boolean", "boolean").contains(type.describe())
                                                || type == ResolvedPrimitiveType.BOOLEAN)) {
                return objectReferenceType;
            }
        }
        return types.get(0);
    }

    public ResolvedType visit(ListCreationLiteralExpressionElement node, Boolean solveLambdas) {
        return node.getValue().accept(this, solveLambdas);
    }

    public ResolvedType visit(MapCreationLiteralExpression node, Boolean solveLambdas) {
        if (node.getExpressions().isEmpty()) {
            return mapReferenceType;
        }
        Expression firstEntry = node.getExpressions().get(0);
        if (firstEntry instanceof MapCreationLiteralExpressionKeyValuePair pair) {
            ResolvedType keyType = pair.getKey().accept(this, solveLambdas);
            ResolvedType valueType = pair.getValue().accept(this, solveLambdas);
            return new ReferenceTypeImpl(typeSolver.solveType("java.util.Map"), List.of(keyType, valueType));
        }
        return mapReferenceType;
    }

    public ResolvedType visit(MapCreationLiteralExpressionKeyValuePair node, Boolean solveLambdas) {
        return mapEntryReferenceType;
    }

    public ResolvedType visit(NullSafeFieldAccessExpr node, Boolean solveLambdas) {
        ResolvedType scopeType = node.getScope().accept(this, solveLambdas);
        if (!scopeType.isReferenceType()) {
            return objectReferenceType;
        }
        var typeDecl = scopeType.asReferenceType().getTypeDeclaration().orElse(null);
        if (typeDecl == null) {
            return objectReferenceType;
        }
        String fieldName = node.getName().getId();
        if (typeDecl.hasField(fieldName)) {
            return typeDecl.getField(fieldName).getType();
        }
        throw new UnsolvedSymbolException(fieldName);
    }

    public ResolvedType visit(NullSafeMethodCallExpr node, Boolean solveLambdas) {
        if (node.getScope().isEmpty()) {
            throw new IllegalStateException("Null-safe method call without scope: " + node);
        }
        ResolvedType scopeType = node.getScope().get().accept(this, solveLambdas);
        if (!scopeType.isReferenceType()) {
            return objectReferenceType;
        }
        String methodName = node.getName().getId();
        int argCount = node.getArguments().size();
        for (ResolvedMethodDeclaration method : scopeType.asReferenceType().getAllMethods()) {
            if (method.getName().equals(methodName) && method.getNumberOfParams() == argCount) {
                return method.getReturnType();
            }
        }
        return objectReferenceType;
    }

    public ResolvedType visit(OOPathExpr node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(OOPathChunk node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(RuleDeclaration node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(RuleBody node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(RulePattern node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(RuleJoinedPatterns node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(RuleConsequence node, Boolean solveLambdas) {
        return objectReferenceType;
    }


    public ResolvedType visit(ModifyStatement node, Boolean solveLambdas) {
        return ResolvedVoidType.INSTANCE;
    }

    public ResolvedType visit(WithStatement node, Boolean solveLambdas) {
        return ResolvedVoidType.INSTANCE;
    }

    public ResolvedType visit(CompactWithExpression node, Boolean solveLambdas) {
        return node.getTarget().accept(this, solveLambdas);
    }

    public ResolvedType visit(BigIntegerLiteralExpr node, Boolean solveLambdas) {
        return bigIntegerReferenceType;
    }

    public ResolvedType visit(BigDecimalLiteralExpr node, Boolean solveLambdas) {
        return bigDecimalReferenceType;
    }

    @Override
    public ResolvedType visit(NameExpr node, Boolean solveLambdas) {
        ResolvedType type;
        try {
            type = super.visit(node, solveLambdas);
        } catch (UnsolvedSymbolException e) {
            // The solver does not find the name of a pattern, as in "o instanceof Person p".
            type = facade.convertToUsage(findPattern(node).orElseThrow(() -> e).getType());
        }
        // The solver gives a lambda parameter the type "a supertype of Person", which has no members to look up. The
        // type of the parameter is Person itself (JLS 9.9).
        if (type.isConstraint()) {
            type = type.asConstraintType().getBound();
        }
        return type.isWildcard() && type.asWildcard().isBounded() ? type.asWildcard().getBoundedType() : type;
    }

    /** The solver does not know what is behind a qualified class name, as in <code>java.time.LocalDate.MIN</code>. */
    @Override
    public ResolvedType visit(com.github.javaparser.ast.expr.FieldAccessExpr node, Boolean solveLambdas) {
        try {
            return super.visit(node, solveLambdas);
        } catch (UnsolvedSymbolException e) {
            var type = findQualified(node);
            if (type.isPresent()) {
                return new ReferenceTypeImpl(type.get());
            }
            return findQualified(node.getScope()).filter(owner -> owner.hasField(node.getNameAsString()))
                                                 .orElseThrow(() -> e).getField(node.getNameAsString()).getType();
        }
    }

    /** The text of a name such as <code>java.util.List</code>, or null if the expression is something else. */
    public static String qualifiedName(com.github.javaparser.ast.expr.Expression expr) {
        if (expr instanceof DrlNameExpr name) {return name.getNameAsString();}
        if (expr instanceof NameExpr name) {return name.getNameAsString();}
        String scope = expr instanceof com.github.javaparser.ast.expr.FieldAccessExpr access ? qualifiedName(access.getScope()) : null;
        return scope == null ? null : scope + "." + expr.asFieldAccessExpr().getNameAsString();
    }

    private Optional<com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration> findQualified(com.github.javaparser.ast.expr.Expression name) {
        String text = qualifiedName(name);
        if (text == null || !text.contains(".")) {
            return Optional.empty();
        }
        try {
            var found = typeSolver.tryToSolveType(text);
            return found.isSolved() ? Optional.of(found.getCorrespondingDeclaration()) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // a record, which the solver does not support
        }
    }

    /**
     * The solver takes a type variable from the first argument that has it, and so <code>Arrays.asList("a", 1)</code>
     * for a list of strings. If the others have another type, all that is said here is that it is an object.
     */
    @Override
    public ResolvedType visit(MethodCallExpr node, Boolean solveLambdas) {
        MethodUsage  method   = facade.solveMethodAsUsage(node);
        ResolvedType returned = method.returnType();
        ResolvedType declared = method.getDeclaration().getReturnType();
        if (node.getTypeArguments().isPresent() || node.getArguments().size() < 2 || !returned.isReferenceType()) {
            return returned;
        }
        for (ResolvedTypeParameterDeclaration variable : method.getDeclaration().getTypeParameters()) {
            if (argumentsDiffer(node, method.getDeclaration(), variable)) {
                declared = declared.replaceTypeVariables(variable, objectReferenceType);
                returned = declared;
            }
        }
        return returned;
    }

    private boolean argumentsDiffer(MethodCallExpr call, ResolvedMethodDeclaration method, ResolvedTypeParameterDeclaration variable) {
        String first = null;
        for (int i = 0; i < call.getArguments().size(); i++) {
            ResolvedParameterDeclaration parameter = method.getParam(Math.min(i, method.getNumberOfParams() - 1));
            ResolvedType type = parameter.isVariadic() ? parameter.getType().asArrayType().getComponentType() : parameter.getType();
            if (!type.isTypeVariable() || !type.asTypeParameter().equals(variable)) {
                continue;
            }
            ResolvedType argument = facade.getType(call.getArgument(i));
            if (argument.isNull()) {
                continue;
            }
            String name = argument.isPrimitive() ? argument.asPrimitive().getBoxTypeQName() : argument.describe();
            if (first != null && !first.equals(name)) {
                return true;
            }
            first = name;
        }
        return false;
    }

    /** The nearest pattern that declares the name. */
    private static Optional<TypePatternExpr> findPattern(NameExpr name) {
        Optional<Node> ancestor = name.getParentNode();
        while (ancestor.isPresent()) {
            Optional<TypePatternExpr> pattern = ancestor.get().findFirst(
                    TypePatternExpr.class, p -> p.getNameAsString().equals(name.getNameAsString()));
            if (pattern.isPresent()) {
                return pattern;
            }
            ancestor = ancestor.get().getParentNode();
        }
        return Optional.empty();
    }

    public ResolvedType visit(DrlNameExpr node, Boolean solveLambdas) {
        return visit((NameExpr) node, solveLambdas);
    }

    public ResolvedType visit(DrlxExpression node, Boolean solveLambdas) {
        return node.getExpr().accept(this, solveLambdas);
    }

    public ResolvedType visit(InfixOperatorExpr node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(BareSuffixExpr node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(HashTagExpr node, Boolean solveLambdas) {
        return objectReferenceType;
    }
}
