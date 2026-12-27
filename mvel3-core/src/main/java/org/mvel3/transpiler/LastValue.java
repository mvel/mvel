package org.mvel3.transpiler;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.BreakStmt;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.EmptyStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.LabeledStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.SynchronizedStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;

import java.util.function.Predicate;

/**
 * The value of code is that of its last statement. An <code>if</code>, <code>switch</code> or <code>try</code> has the
 * value of the branch that runs, and a loop that of the last time its body ran to the end. The value is null if
 * nothing runs, or if the statement has none, such as a call of a void method.
 */
public final class LastValue {

    /** The variable that holds the value where the last statement is not a plain expression. */
    private static final String NAME = "__value";

    private final Predicate<Expression> isVoid;

    private LastValue(Predicate<Expression> isVoid) {
        this.isVoid = isVoid;
    }

    /** Whether the expression reads the variable of {@link #store}. */
    public static boolean isStored(Expression expr) {
        return expr instanceof NameExpr name && name.getNameAsString().equals(NAME);
    }

    /** Whether the value of the statement can be that of the whole code. */
    static boolean isLast(Statement stmt, Node code) {
        Node node = stmt;
        while (node != code) {
            Node parent = node.getParentNode().orElse(null);
            if (parent == null || !isLastIn(parent, node)) {
                return false;
            }
            node = parent;
        }
        return true;
    }

    private static boolean isLastIn(Node parent, Node node) {
        if (parent instanceof BlockStmt block) {
            return block.getStatements().getLast().orElse(null) == node;
        }
        if (parent instanceof SwitchEntry entry) {
            return lastOf(entry) == node;
        }
        if (parent instanceof TryStmt tryStmt) {
            return tryStmt.getTryBlock() == node || node instanceof CatchClause;
        }
        if (parent instanceof ExpressionStmt) {
            return node instanceof SwitchExpr;
        }
        return parent instanceof IfStmt || parent instanceof CatchClause || parent instanceof LabeledStmt
               || parent instanceof SynchronizedStmt || parent instanceof SwitchStmt || parent instanceof SwitchExpr
               || bodyOf(parent) != null;
    }

    /** The last statement of a case, not counting the <code>break</code> that ends it, or null if there is none. */
    private static Statement lastOf(SwitchEntry entry) {
        NodeList<Statement> stmts = entry.getStatements();
        int                 last  = stmts.size() - 1;
        if (last > 0 && stmts.get(last) instanceof BreakStmt breakStmt && breakStmt.getLabel().isEmpty()) {
            last--;
        }
        return last < 0 ? null : stmts.get(last);
    }

    private static Statement bodyOf(Node loop) {
        return loop instanceof ForStmt forStmt ? forStmt.getBody()
               : loop instanceof ForEachStmt forEachStmt ? forEachStmt.getBody()
               : loop instanceof WhileStmt whileStmt ? whileStmt.getBody()
               : loop instanceof DoStmt doStmt ? doStmt.getBody() : null;
    }

    /**
     * Stores the value of the last statement of the block in a variable, which is declared before it.
     *
     * @param isVoid whether an expression has no value
     * @return the name of the variable, or null if the last statement never has a value
     */
    public static String store(BlockStmt code, Predicate<Expression> isVoid) {
        LastValue value = new LastValue(isVoid);
        if (code.findFirst(ExpressionStmt.class, stmt -> isLast(stmt, code) && value.hasValue(stmt.getExpression())).isEmpty()) {
            return null;
        }
        int last = code.getStatements().size() - 1;
        value.store(code.getStatement(last), false);
        code.getStatements().add(last, com.github.javaparser.StaticJavaParser.parseStatement("Object " + NAME + " = null;"));
        return NAME;
    }

    /** @param mayBeSet whether the variable may have the value of an earlier statement */
    private void store(Statement stmt, boolean mayBeSet) {
        if (Reachability.isEnd(stmt)) {
            return;
        }
        if (stmt instanceof BlockStmt block) {
            if (block.isEmpty()) {
                if (mayBeSet) {block.addStatement(noValue());}
            } else {
                store(block.getStatements().getLast().get(), mayBeSet);
            }
        } else if (stmt instanceof ExpressionStmt expressionStmt) {
            store(expressionStmt, mayBeSet);
        } else if (stmt instanceof IfStmt ifStmt) {
            if (mayBeSet && ifStmt.getElseStmt().isEmpty()) {
                ifStmt.setElseStmt(new BlockStmt().addStatement(noValue()));
            } else {
                ifStmt.getElseStmt().ifPresent(other -> store(other, mayBeSet));
            }
            store(ifStmt.getThenStmt(), mayBeSet);
        } else if (stmt instanceof SwitchStmt switchStmt) {
            storeCases(switchStmt.getEntries());
            if (mayBeSet) {addBefore(stmt);}
        } else if (stmt instanceof TryStmt tryStmt) {
            store(tryStmt.getTryBlock(), mayBeSet);
            tryStmt.getCatchClauses().forEach(clause -> store(clause.getBody(), true));
        } else if (stmt instanceof SynchronizedStmt synchronizedStmt) {
            store(synchronizedStmt.getBody(), mayBeSet);
        } else if (stmt instanceof LabeledStmt labeled) {
            store(labeled.getStatement(), false);
            if (mayBeSet) {addBefore(stmt);}
        } else if (bodyOf(stmt) != null) {
            store(bodyOf(stmt), true);
            if (mayBeSet) {addBefore(stmt);}
        } else if (stmt instanceof EmptyStmt) {
            if (mayBeSet) {stmt.replace(noValue());}
        } else if (mayBeSet) {
            addAfter(stmt, noValue());
        }
    }

    private void storeCases(NodeList<SwitchEntry> entries) {
        for (SwitchEntry entry : entries) {
            Statement last = lastOf(entry);
            if (last != null) {store(last, true);}
        }
    }

    private boolean hasValue(Expression expr) {
        return expr.isVariableDeclarationExpr()
               ? expr.asVariableDeclarationExpr().getVariables().getLast().get().getInitializer().isPresent()
               : !(expr instanceof LambdaExpr || isVoid.test(expr));
    }

    private void store(ExpressionStmt stmt, boolean mayBeSet) {
        Expression expr = stmt.getExpression();
        if (!hasValue(expr)) {
            if (mayBeSet) {addAfter(stmt, noValue());}
        } else if (expr.isVariableDeclarationExpr()) {
            addAfter(stmt, assign(new NameExpr(expr.asVariableDeclarationExpr().getVariables().getLast().get().getNameAsString())));
        } else {
            stmt.setExpression(new AssignExpr(new NameExpr(NAME), new NullLiteralExpr(), AssignExpr.Operator.ASSIGN));
            stmt.getExpression().asAssignExpr().setValue(expr);
        }
    }

    private static Statement noValue() {
        return assign(new NullLiteralExpr());
    }

    private static Statement assign(Expression value) {
        return new ExpressionStmt(new AssignExpr(new NameExpr(NAME), value, AssignExpr.Operator.ASSIGN));
    }

    private static void addBefore(Statement stmt) {
        add(stmt, noValue(), 0);
    }

    private static void addAfter(Statement stmt, Statement added) {
        add(stmt, added, 1);
    }

    private static void add(Statement stmt, Statement added, int offset) {
        Node parent = stmt.getParentNode().orElseThrow();
        NodeList<Statement> stmts = parent instanceof BlockStmt block ? block.getStatements()
                                    : parent instanceof SwitchEntry entry && entry.getType() != SwitchEntry.Type.EXPRESSION
                                      ? entry.getStatements() : null;
        if (stmts == null) {
            BlockStmt block = new BlockStmt();
            stmt.replace(block);
            if (parent instanceof SwitchEntry entry) {entry.setType(SwitchEntry.Type.BLOCK);}
            block.addStatement(stmt);
            stmts = block.getStatements();
        }
        for (int i = 0; i < stmts.size(); i++) {
            if (stmts.get(i) == stmt) {
                stmts.add(i + offset, added);
                return;
            }
        }
    }
}
