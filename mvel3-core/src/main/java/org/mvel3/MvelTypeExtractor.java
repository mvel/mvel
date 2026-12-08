package org.mvel3;

import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.model.typesystem.LazyType;
import com.github.javaparser.resolution.model.typesystem.ReferenceTypeImpl;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.resolution.types.ResolvedVoidType;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import com.github.javaparser.symbolsolver.javaparsermodel.TypeExtractor;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.CompactWithExpression;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.DrlxExpression;
import org.mvel3.parser.ast.expr.FullyQualifiedInlineCastExpr;
import org.mvel3.parser.ast.expr.HalfBinaryExpr;
import org.mvel3.parser.ast.expr.HalfPointFreeExpr;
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
import org.mvel3.parser.ast.expr.TemporalLiteralChunkExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralInfiniteChunkExpr;
import org.mvel3.parser.ast.expr.WithStatement;

import java.util.List;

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
        if (n instanceof TemporalLiteralExpr) {return visit((TemporalLiteralExpr) n, solveLambdas);}
        if (n instanceof TemporalLiteralChunkExpr) {return visit((TemporalLiteralChunkExpr) n, solveLambdas);}
        if (n instanceof TemporalLiteralInfiniteChunkExpr) {
            return visit((TemporalLiteralInfiniteChunkExpr) n, solveLambdas);
        }
        if (n instanceof ModifyStatement) {return visit((ModifyStatement) n, solveLambdas);}
        if (n instanceof WithStatement) {return visit((WithStatement) n, solveLambdas);}
        if (n instanceof CompactWithExpression) {return visit((CompactWithExpression) n, solveLambdas);}
        if (n instanceof BigIntegerLiteralExpr) {return visit((BigIntegerLiteralExpr) n, solveLambdas);}
        if (n instanceof BigDecimalLiteralExpr) {return visit((BigDecimalLiteralExpr) n, solveLambdas);}
        if (n instanceof DrlNameExpr) {return visit((DrlNameExpr) n, solveLambdas);}
        if (n instanceof DrlxExpression) {return visit((DrlxExpression) n, solveLambdas);}
        if (n instanceof InfixOperatorExpr) {return visit((InfixOperatorExpr) n, solveLambdas);}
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
        ResolvedType elementType = node.getExpressions().get(0).accept(this, solveLambdas);
        return new ReferenceTypeImpl(typeSolver.solveType("java.util.List"), List.of(elementType));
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

    public ResolvedType visit(TemporalLiteralExpr node, Boolean solveLambdas) {
        return objectReferenceType;
    }

    public ResolvedType visit(TemporalLiteralChunkExpr node, Boolean solveLambdas) {
        return ResolvedPrimitiveType.INT;
    }

    public ResolvedType visit(TemporalLiteralInfiniteChunkExpr node, Boolean solveLambdas) {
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

    public ResolvedType visit(DrlNameExpr node, Boolean solveLambdas) {
        return visit((NameExpr) node, solveLambdas);
    }

    public ResolvedType visit(DrlxExpression node, Boolean solveLambdas) {
        return node.getExpr().accept(this, solveLambdas);
    }

    public ResolvedType visit(InfixOperatorExpr node, Boolean solveLambdas) {
        return objectReferenceType;
    }
}
