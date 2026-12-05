package org.mvel3.parser.ast.visitor;

import java.util.Optional;
import java.util.function.Consumer;
import static com.github.javaparser.utils.CodeGenerationUtils.f;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.body.BodyDeclaration;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.CompactWithExpression;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.DrlxExpression;
import org.mvel3.parser.ast.expr.FullyQualifiedInlineCastExpr;
import org.mvel3.parser.ast.expr.HalfBinaryExpr;
import org.mvel3.parser.ast.expr.HalfPointFreeExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.InlineCastExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ModifyStatement;
import org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr;
import org.mvel3.parser.ast.expr.NullSafeMethodCallExpr;
import org.mvel3.parser.ast.expr.OOPathChunk;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.PointFreeExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralChunkExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralExpr;
import org.mvel3.parser.ast.expr.TemporalLiteralInfiniteChunkExpr;
import org.mvel3.parser.ast.expr.WithStatement;

public final class MvelExpressions {

    private MvelExpressions() {
    }

    public static boolean isBigDecimalLiteralExpr(Expression e) {
        return e instanceof BigDecimalLiteralExpr;
    }

    public static BigDecimalLiteralExpr asBigDecimalLiteralExpr(Expression e) {
        if (!(e instanceof BigDecimalLiteralExpr)) {
            throw new IllegalStateException(f("%s is not BigDecimalLiteralExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (BigDecimalLiteralExpr) e;
    }

    public static Optional<BigDecimalLiteralExpr> toBigDecimalLiteralExpr(Expression e) {
        return e instanceof BigDecimalLiteralExpr ? Optional.of((BigDecimalLiteralExpr) e) : Optional.empty();
    }

    public static void ifBigDecimalLiteralExpr(Expression e, Consumer<BigDecimalLiteralExpr> action) {
        if (e instanceof BigDecimalLiteralExpr)
            action.accept((BigDecimalLiteralExpr) e);
    }

    public static boolean isBigIntegerLiteralExpr(Expression e) {
        return e instanceof BigIntegerLiteralExpr;
    }

    public static BigIntegerLiteralExpr asBigIntegerLiteralExpr(Expression e) {
        if (!(e instanceof BigIntegerLiteralExpr)) {
            throw new IllegalStateException(f("%s is not BigIntegerLiteralExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (BigIntegerLiteralExpr) e;
    }

    public static Optional<BigIntegerLiteralExpr> toBigIntegerLiteralExpr(Expression e) {
        return e instanceof BigIntegerLiteralExpr ? Optional.of((BigIntegerLiteralExpr) e) : Optional.empty();
    }

    public static void ifBigIntegerLiteralExpr(Expression e, Consumer<BigIntegerLiteralExpr> action) {
        if (e instanceof BigIntegerLiteralExpr)
            action.accept((BigIntegerLiteralExpr) e);
    }

    public static boolean isCompactWithExpression(Expression e) {
        return e instanceof CompactWithExpression;
    }

    public static CompactWithExpression asCompactWithExpression(Expression e) {
        if (!(e instanceof CompactWithExpression)) {
            throw new IllegalStateException(f("%s is not CompactWithExpression, it is %s", e, e.getClass().getSimpleName()));
        }
        return (CompactWithExpression) e;
    }

    public static Optional<CompactWithExpression> toCompactWithExpression(Expression e) {
        return e instanceof CompactWithExpression ? Optional.of((CompactWithExpression) e) : Optional.empty();
    }

    public static void ifCompactWithExpression(Expression e, Consumer<CompactWithExpression> action) {
        if (e instanceof CompactWithExpression)
            action.accept((CompactWithExpression) e);
    }

    public static boolean isDrlNameExpr(Expression e) {
        return e instanceof DrlNameExpr;
    }

    public static DrlNameExpr asDrlNameExpr(Expression e) {
        if (!(e instanceof DrlNameExpr)) {
            throw new IllegalStateException(f("%s is not DrlNameExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (DrlNameExpr) e;
    }

    public static Optional<DrlNameExpr> toDrlNameExpr(Expression e) {
        return e instanceof DrlNameExpr ? Optional.of((DrlNameExpr) e) : Optional.empty();
    }

    public static void ifDrlNameExpr(Expression e, Consumer<DrlNameExpr> action) {
        if (e instanceof DrlNameExpr)
            action.accept((DrlNameExpr) e);
    }

    public static boolean isDrlxExpression(Expression e) {
        return e instanceof DrlxExpression;
    }

    public static DrlxExpression asDrlxExpression(Expression e) {
        if (!(e instanceof DrlxExpression)) {
            throw new IllegalStateException(f("%s is not DrlxExpression, it is %s", e, e.getClass().getSimpleName()));
        }
        return (DrlxExpression) e;
    }

    public static Optional<DrlxExpression> toDrlxExpression(Expression e) {
        return e instanceof DrlxExpression ? Optional.of((DrlxExpression) e) : Optional.empty();
    }

    public static void ifDrlxExpression(Expression e, Consumer<DrlxExpression> action) {
        if (e instanceof DrlxExpression)
            action.accept((DrlxExpression) e);
    }

    public static boolean isFullyQualifiedInlineCastExpr(Expression e) {
        return e instanceof FullyQualifiedInlineCastExpr;
    }

    public static FullyQualifiedInlineCastExpr asFullyQualifiedInlineCastExpr(Expression e) {
        if (!(e instanceof FullyQualifiedInlineCastExpr)) {
            throw new IllegalStateException(f("%s is not FullyQualifiedInlineCastExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (FullyQualifiedInlineCastExpr) e;
    }

    public static Optional<FullyQualifiedInlineCastExpr> toFullyQualifiedInlineCastExpr(Expression e) {
        return e instanceof FullyQualifiedInlineCastExpr ? Optional.of((FullyQualifiedInlineCastExpr) e) : Optional.empty();
    }

    public static void ifFullyQualifiedInlineCastExpr(Expression e, Consumer<FullyQualifiedInlineCastExpr> action) {
        if (e instanceof FullyQualifiedInlineCastExpr)
            action.accept((FullyQualifiedInlineCastExpr) e);
    }

    public static boolean isHalfBinaryExpr(Expression e) {
        return e instanceof HalfBinaryExpr;
    }

    public static HalfBinaryExpr asHalfBinaryExpr(Expression e) {
        if (!(e instanceof HalfBinaryExpr)) {
            throw new IllegalStateException(f("%s is not HalfBinaryExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (HalfBinaryExpr) e;
    }

    public static Optional<HalfBinaryExpr> toHalfBinaryExpr(Expression e) {
        return e instanceof HalfBinaryExpr ? Optional.of((HalfBinaryExpr) e) : Optional.empty();
    }

    public static void ifHalfBinaryExpr(Expression e, Consumer<HalfBinaryExpr> action) {
        if (e instanceof HalfBinaryExpr)
            action.accept((HalfBinaryExpr) e);
    }

    public static boolean isHalfPointFreeExpr(Expression e) {
        return e instanceof HalfPointFreeExpr;
    }

    public static HalfPointFreeExpr asHalfPointFreeExpr(Expression e) {
        if (!(e instanceof HalfPointFreeExpr)) {
            throw new IllegalStateException(f("%s is not HalfPointFreeExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (HalfPointFreeExpr) e;
    }

    public static Optional<HalfPointFreeExpr> toHalfPointFreeExpr(Expression e) {
        return e instanceof HalfPointFreeExpr ? Optional.of((HalfPointFreeExpr) e) : Optional.empty();
    }

    public static void ifHalfPointFreeExpr(Expression e, Consumer<HalfPointFreeExpr> action) {
        if (e instanceof HalfPointFreeExpr)
            action.accept((HalfPointFreeExpr) e);
    }

    public static boolean isInfixOperatorExpr(Expression e) {
        return e instanceof InfixOperatorExpr;
    }

    public static InfixOperatorExpr asInfixOperatorExpr(Expression e) {
        if (!(e instanceof InfixOperatorExpr)) {
            throw new IllegalStateException(f("%s is not InfixOperatorExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (InfixOperatorExpr) e;
    }

    public static Optional<InfixOperatorExpr> toInfixOperatorExpr(Expression e) {
        return e instanceof InfixOperatorExpr ? Optional.of((InfixOperatorExpr) e) : Optional.empty();
    }

    public static void ifInfixOperatorExpr(Expression e, Consumer<InfixOperatorExpr> action) {
        if (e instanceof InfixOperatorExpr)
            action.accept((InfixOperatorExpr) e);
    }

    public static boolean isInlineCastExpr(Expression e) {
        return e instanceof InlineCastExpr;
    }

    public static InlineCastExpr asInlineCastExpr(Expression e) {
        if (!(e instanceof InlineCastExpr)) {
            throw new IllegalStateException(f("%s is not InlineCastExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (InlineCastExpr) e;
    }

    public static Optional<InlineCastExpr> toInlineCastExpr(Expression e) {
        return e instanceof InlineCastExpr ? Optional.of((InlineCastExpr) e) : Optional.empty();
    }

    public static void ifInlineCastExpr(Expression e, Consumer<InlineCastExpr> action) {
        if (e instanceof InlineCastExpr)
            action.accept((InlineCastExpr) e);
    }

    public static boolean isListCreationLiteralExpressionElement(Expression e) {
        return e instanceof ListCreationLiteralExpressionElement;
    }

    public static ListCreationLiteralExpressionElement asListCreationLiteralExpressionElement(Expression e) {
        if (!(e instanceof ListCreationLiteralExpressionElement)) {
            throw new IllegalStateException(f("%s is not ListCreationLiteralExpressionElement, it is %s", e, e.getClass().getSimpleName()));
        }
        return (ListCreationLiteralExpressionElement) e;
    }

    public static Optional<ListCreationLiteralExpressionElement> toListCreationLiteralExpressionElement(Expression e) {
        return e instanceof ListCreationLiteralExpressionElement ? Optional.of((ListCreationLiteralExpressionElement) e) : Optional.empty();
    }

    public static void ifListCreationLiteralExpressionElement(Expression e, Consumer<ListCreationLiteralExpressionElement> action) {
        if (e instanceof ListCreationLiteralExpressionElement)
            action.accept((ListCreationLiteralExpressionElement) e);
    }

    public static boolean isListCreationLiteralExpression(Expression e) {
        return e instanceof ListCreationLiteralExpression;
    }

    public static ListCreationLiteralExpression asListCreationLiteralExpression(Expression e) {
        if (!(e instanceof ListCreationLiteralExpression)) {
            throw new IllegalStateException(f("%s is not ListCreationLiteralExpression, it is %s", e, e.getClass().getSimpleName()));
        }
        return (ListCreationLiteralExpression) e;
    }

    public static Optional<ListCreationLiteralExpression> toListCreationLiteralExpression(Expression e) {
        return e instanceof ListCreationLiteralExpression ? Optional.of((ListCreationLiteralExpression) e) : Optional.empty();
    }

    public static void ifListCreationLiteralExpression(Expression e, Consumer<ListCreationLiteralExpression> action) {
        if (e instanceof ListCreationLiteralExpression)
            action.accept((ListCreationLiteralExpression) e);
    }

    public static boolean isMapCreationLiteralExpressionKeyValuePair(Expression e) {
        return e instanceof MapCreationLiteralExpressionKeyValuePair;
    }

    public static MapCreationLiteralExpressionKeyValuePair asMapCreationLiteralExpressionKeyValuePair(Expression e) {
        if (!(e instanceof MapCreationLiteralExpressionKeyValuePair)) {
            throw new IllegalStateException(f("%s is not MapCreationLiteralExpressionKeyValuePair, it is %s", e, e.getClass().getSimpleName()));
        }
        return (MapCreationLiteralExpressionKeyValuePair) e;
    }

    public static Optional<MapCreationLiteralExpressionKeyValuePair> toMapCreationLiteralExpressionKeyValuePair(Expression e) {
        return e instanceof MapCreationLiteralExpressionKeyValuePair ? Optional.of((MapCreationLiteralExpressionKeyValuePair) e) : Optional.empty();
    }

    public static void ifMapCreationLiteralExpressionKeyValuePair(Expression e, Consumer<MapCreationLiteralExpressionKeyValuePair> action) {
        if (e instanceof MapCreationLiteralExpressionKeyValuePair)
            action.accept((MapCreationLiteralExpressionKeyValuePair) e);
    }

    public static boolean isMapCreationLiteralExpression(Expression e) {
        return e instanceof MapCreationLiteralExpression;
    }

    public static MapCreationLiteralExpression asMapCreationLiteralExpression(Expression e) {
        if (!(e instanceof MapCreationLiteralExpression)) {
            throw new IllegalStateException(f("%s is not MapCreationLiteralExpression, it is %s", e, e.getClass().getSimpleName()));
        }
        return (MapCreationLiteralExpression) e;
    }

    public static Optional<MapCreationLiteralExpression> toMapCreationLiteralExpression(Expression e) {
        return e instanceof MapCreationLiteralExpression ? Optional.of((MapCreationLiteralExpression) e) : Optional.empty();
    }

    public static void ifMapCreationLiteralExpression(Expression e, Consumer<MapCreationLiteralExpression> action) {
        if (e instanceof MapCreationLiteralExpression)
            action.accept((MapCreationLiteralExpression) e);
    }

    public static boolean isModifyStatement(Statement e) {
        return e instanceof ModifyStatement;
    }

    public static ModifyStatement asModifyStatement(Statement e) {
        if (!(e instanceof ModifyStatement)) {
            throw new IllegalStateException(f("%s is not ModifyStatement, it is %s", e, e.getClass().getSimpleName()));
        }
        return (ModifyStatement) e;
    }

    public static Optional<ModifyStatement> toModifyStatement(Statement e) {
        return e instanceof ModifyStatement ? Optional.of((ModifyStatement) e) : Optional.empty();
    }

    public static void ifModifyStatement(Statement e, Consumer<ModifyStatement> action) {
        if (e instanceof ModifyStatement)
            action.accept((ModifyStatement) e);
    }

    public static boolean isNullSafeFieldAccessExpr(Expression e) {
        return e instanceof NullSafeFieldAccessExpr;
    }

    public static NullSafeFieldAccessExpr asNullSafeFieldAccessExpr(Expression e) {
        if (!(e instanceof NullSafeFieldAccessExpr)) {
            throw new IllegalStateException(f("%s is not NullSafeFieldAccessExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (NullSafeFieldAccessExpr) e;
    }

    public static Optional<NullSafeFieldAccessExpr> toNullSafeFieldAccessExpr(Expression e) {
        return e instanceof NullSafeFieldAccessExpr ? Optional.of((NullSafeFieldAccessExpr) e) : Optional.empty();
    }

    public static void ifNullSafeFieldAccessExpr(Expression e, Consumer<NullSafeFieldAccessExpr> action) {
        if (e instanceof NullSafeFieldAccessExpr)
            action.accept((NullSafeFieldAccessExpr) e);
    }

    public static boolean isNullSafeMethodCallExpr(Expression e) {
        return e instanceof NullSafeMethodCallExpr;
    }

    public static NullSafeMethodCallExpr asNullSafeMethodCallExpr(Expression e) {
        if (!(e instanceof NullSafeMethodCallExpr)) {
            throw new IllegalStateException(f("%s is not NullSafeMethodCallExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (NullSafeMethodCallExpr) e;
    }

    public static Optional<NullSafeMethodCallExpr> toNullSafeMethodCallExpr(Expression e) {
        return e instanceof NullSafeMethodCallExpr ? Optional.of((NullSafeMethodCallExpr) e) : Optional.empty();
    }

    public static void ifNullSafeMethodCallExpr(Expression e, Consumer<NullSafeMethodCallExpr> action) {
        if (e instanceof NullSafeMethodCallExpr)
            action.accept((NullSafeMethodCallExpr) e);
    }

    public static boolean isOOPathChunk(Expression e) {
        return e instanceof OOPathChunk;
    }

    public static OOPathChunk asOOPathChunk(Expression e) {
        if (!(e instanceof OOPathChunk)) {
            throw new IllegalStateException(f("%s is not OOPathChunk, it is %s", e, e.getClass().getSimpleName()));
        }
        return (OOPathChunk) e;
    }

    public static Optional<OOPathChunk> toOOPathChunk(Expression e) {
        return e instanceof OOPathChunk ? Optional.of((OOPathChunk) e) : Optional.empty();
    }

    public static void ifOOPathChunk(Expression e, Consumer<OOPathChunk> action) {
        if (e instanceof OOPathChunk)
            action.accept((OOPathChunk) e);
    }

    public static boolean isOOPathExpr(Expression e) {
        return e instanceof OOPathExpr;
    }

    public static OOPathExpr asOOPathExpr(Expression e) {
        if (!(e instanceof OOPathExpr)) {
            throw new IllegalStateException(f("%s is not OOPathExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (OOPathExpr) e;
    }

    public static Optional<OOPathExpr> toOOPathExpr(Expression e) {
        return e instanceof OOPathExpr ? Optional.of((OOPathExpr) e) : Optional.empty();
    }

    public static void ifOOPathExpr(Expression e, Consumer<OOPathExpr> action) {
        if (e instanceof OOPathExpr)
            action.accept((OOPathExpr) e);
    }

    public static boolean isPointFreeExpr(Expression e) {
        return e instanceof PointFreeExpr;
    }

    public static PointFreeExpr asPointFreeExpr(Expression e) {
        if (!(e instanceof PointFreeExpr)) {
            throw new IllegalStateException(f("%s is not PointFreeExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (PointFreeExpr) e;
    }

    public static Optional<PointFreeExpr> toPointFreeExpr(Expression e) {
        return e instanceof PointFreeExpr ? Optional.of((PointFreeExpr) e) : Optional.empty();
    }

    public static void ifPointFreeExpr(Expression e, Consumer<PointFreeExpr> action) {
        if (e instanceof PointFreeExpr)
            action.accept((PointFreeExpr) e);
    }

    public static boolean isTemporalLiteralChunkExpr(Expression e) {
        return e instanceof TemporalLiteralChunkExpr;
    }

    public static TemporalLiteralChunkExpr asTemporalLiteralChunkExpr(Expression e) {
        if (!(e instanceof TemporalLiteralChunkExpr)) {
            throw new IllegalStateException(f("%s is not TemporalLiteralChunkExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (TemporalLiteralChunkExpr) e;
    }

    public static Optional<TemporalLiteralChunkExpr> toTemporalLiteralChunkExpr(Expression e) {
        return e instanceof TemporalLiteralChunkExpr ? Optional.of((TemporalLiteralChunkExpr) e) : Optional.empty();
    }

    public static void ifTemporalLiteralChunkExpr(Expression e, Consumer<TemporalLiteralChunkExpr> action) {
        if (e instanceof TemporalLiteralChunkExpr)
            action.accept((TemporalLiteralChunkExpr) e);
    }

    public static boolean isTemporalLiteralExpr(Expression e) {
        return e instanceof TemporalLiteralExpr;
    }

    public static TemporalLiteralExpr asTemporalLiteralExpr(Expression e) {
        if (!(e instanceof TemporalLiteralExpr)) {
            throw new IllegalStateException(f("%s is not TemporalLiteralExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (TemporalLiteralExpr) e;
    }

    public static Optional<TemporalLiteralExpr> toTemporalLiteralExpr(Expression e) {
        return e instanceof TemporalLiteralExpr ? Optional.of((TemporalLiteralExpr) e) : Optional.empty();
    }

    public static void ifTemporalLiteralExpr(Expression e, Consumer<TemporalLiteralExpr> action) {
        if (e instanceof TemporalLiteralExpr)
            action.accept((TemporalLiteralExpr) e);
    }

    public static boolean isTemporalLiteralInfiniteChunkExpr(Expression e) {
        return e instanceof TemporalLiteralInfiniteChunkExpr;
    }

    public static TemporalLiteralInfiniteChunkExpr asTemporalLiteralInfiniteChunkExpr(Expression e) {
        if (!(e instanceof TemporalLiteralInfiniteChunkExpr)) {
            throw new IllegalStateException(f("%s is not TemporalLiteralInfiniteChunkExpr, it is %s", e, e.getClass().getSimpleName()));
        }
        return (TemporalLiteralInfiniteChunkExpr) e;
    }

    public static Optional<TemporalLiteralInfiniteChunkExpr> toTemporalLiteralInfiniteChunkExpr(Expression e) {
        return e instanceof TemporalLiteralInfiniteChunkExpr ? Optional.of((TemporalLiteralInfiniteChunkExpr) e) : Optional.empty();
    }

    public static void ifTemporalLiteralInfiniteChunkExpr(Expression e, Consumer<TemporalLiteralInfiniteChunkExpr> action) {
        if (e instanceof TemporalLiteralInfiniteChunkExpr)
            action.accept((TemporalLiteralInfiniteChunkExpr) e);
    }

    public static boolean isWithStatement(Statement e) {
        return e instanceof WithStatement;
    }

    public static WithStatement asWithStatement(Statement e) {
        if (!(e instanceof WithStatement)) {
            throw new IllegalStateException(f("%s is not WithStatement, it is %s", e, e.getClass().getSimpleName()));
        }
        return (WithStatement) e;
    }

    public static Optional<WithStatement> toWithStatement(Statement e) {
        return e instanceof WithStatement ? Optional.of((WithStatement) e) : Optional.empty();
    }

    public static void ifWithStatement(Statement e, Consumer<WithStatement> action) {
        if (e instanceof WithStatement)
            action.accept((WithStatement) e);
    }
}
