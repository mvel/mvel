/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.mvel3.bytecode;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.DataKey;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedType;

import java.util.List;

/**
 * Writes the type of a calculation into the source where the solver has it wrong.
 *
 * <p>Java calculates with an int or more (JLS 5.6): {@code ~flags} is an int for a short {@code flags}. The
 * solver says it is a short, and so infers that {@code List.of(~flags)} is a {@code List<Short>}. With
 * {@code List.of((int) (~flags))} it does not. Only outermost calculations are looked at, since only the type of
 * the whole is seen by what is around it.
 */
final class Promotions {

    /** Marks a cast that only says what type its operand already has; {@link IrBuilder} holds it to that. */
    static final DataKey<Boolean> STATES_THE_TYPE = new DataKey<>() { };

    private Promotions() {
    }

    /** @return whether anything was changed */
    static boolean write(CompilationUnit unit) {
        boolean changed = false;
        for (Expression e : unit.findAll(Expression.class, Promotions::isCalculation)) {
            if (isInsideCalculation(e)) {
                continue;
            }
            ResolvedPrimitiveType type = typeOf(e);
            if (type != null && !type.equals(solved(e))) {
                Node parent = e.getParentNode().orElseThrow();
                EnclosedExpr inner = new EnclosedExpr();
                CastExpr cast = new CastExpr(new PrimitiveType(PrimitiveType.Primitive.valueOf(type.name())), inner);
                cast.setData(STATES_THE_TYPE, true);
                e.getRange().ifPresent(range -> {
                    cast.setRange(range);
                    cast.getType().setRange(range);
                    inner.setRange(range);
                });
                parent.replace(e, cast);
                inner.setInner(e);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean isCalculation(Expression e) {
        if (e instanceof UnaryExpr) {
            UnaryExpr.Operator op = ((UnaryExpr) e).getOperator();
            return op == UnaryExpr.Operator.PLUS || op == UnaryExpr.Operator.MINUS || op == UnaryExpr.Operator.BITWISE_COMPLEMENT;
        }
        if (e instanceof BinaryExpr) {
            switch (((BinaryExpr) e).getOperator()) {
                case PLUS: case MINUS: case MULTIPLY: case DIVIDE: case REMAINDER:
                case BINARY_AND: case BINARY_OR: case XOR:
                case LEFT_SHIFT: case SIGNED_RIGHT_SHIFT: case UNSIGNED_RIGHT_SHIFT:
                    return true;
                default:
                    return false;
            }
        }
        return false;
    }

    private static boolean isInsideCalculation(Expression e) {
        Node parent = e.getParentNode().orElse(null);
        while (parent instanceof EnclosedExpr) {
            parent = parent.getParentNode().orElse(null);
        }
        return parent instanceof BinaryExpr || parent instanceof UnaryExpr || parent instanceof CastExpr;
    }

    /** The type of a calculation with numbers, or null if it is something else or an operand is not understood. */
    private static ResolvedPrimitiveType typeOf(Expression e) {
        while (e instanceof EnclosedExpr) {
            e = ((EnclosedExpr) e).getInner();
        }
        if (!isCalculation(e)) {
            ResolvedType type = e.isConditionalExpr() ? null : solved(e);
            if (type != null && type.isReferenceType() && type.asReferenceType().isUnboxable()) {
                type = type.asReferenceType().toUnboxedType().orElse(null);
            }
            return type != null && type.isPrimitive() && type.asPrimitive().isNumeric() ? type.asPrimitive() : null;
        }
        if (e instanceof UnaryExpr) {
            ResolvedPrimitiveType operand = typeOf(((UnaryExpr) e).getExpression());
            return operand == null ? null : promoted(List.of(operand));
        }
        BinaryExpr b = (BinaryExpr) e;
        ResolvedPrimitiveType left = typeOf(b.getLeft());
        ResolvedPrimitiveType right = left == null ? null : typeOf(b.getRight());
        if (right == null) {
            return null;
        }
        switch (b.getOperator()) {
            case LEFT_SHIFT: case SIGNED_RIGHT_SHIFT: case UNSIGNED_RIGHT_SHIFT:
                return promoted(List.of(left));
            default:
                return promoted(List.of(left, right));
        }
    }

    private static ResolvedPrimitiveType promoted(List<ResolvedPrimitiveType> operands) {
        for (ResolvedPrimitiveType wide : List.of(ResolvedPrimitiveType.DOUBLE, ResolvedPrimitiveType.FLOAT, ResolvedPrimitiveType.LONG)) {
            if (operands.contains(wide)) {
                return wide;
            }
        }
        return ResolvedPrimitiveType.INT;
    }

    private static ResolvedType solved(Expression e) {
        try {
            return e.calculateResolvedType();
        } catch (RuntimeException | StackOverflowError unknown) {
            return null;
        }
    }
}
