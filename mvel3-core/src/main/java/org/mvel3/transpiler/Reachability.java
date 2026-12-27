package org.mvel3.transpiler;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.stmt.BreakStmt;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.LabeledStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;

/** Tells where Java sees the end of the code, after which no statement may follow. */
public final class Reachability {

    private Reachability() {
    }

    /** Whether the code after the statement cannot be reached, by the rules of Java (JLS 14.22). */
    public static boolean isEnd(Statement stmt) {
        if (stmt.isReturnStmt() || stmt.isThrowStmt() || stmt.isBreakStmt() || stmt.isContinueStmt() || stmt.isYieldStmt()) {
            return true;
        }
        if (stmt.isBlockStmt()) {
            return hasEnd(stmt.asBlockStmt().getStatements());
        }
        if (stmt.isSynchronizedStmt()) {
            return isEnd(stmt.asSynchronizedStmt().getBody());
        }
        if (stmt.isIfStmt()) {
            IfStmt ifStmt = stmt.asIfStmt();
            if (ifStmt.getElseStmt().isEmpty()) {
                return false;
            }
            return isEnd(ifStmt.getThenStmt()) && isEnd(ifStmt.getElseStmt().get());
        }
        if (stmt.isTryStmt()) {
            TryStmt tryStmt = stmt.asTryStmt();
            if (tryStmt.getFinallyBlock().map(Reachability::isEnd).orElse(false)) {
                return true;
            }
            if (!isEnd(tryStmt.getTryBlock())) {
                return false;
            }
            return tryStmt.getCatchClauses().stream().allMatch(c -> isEnd(c.getBody()));
        }
        if (stmt.isWhileStmt()) {
            return isTrue(stmt.asWhileStmt().getCondition()) && !hasBreak(stmt);
        }
        if (stmt.isDoStmt()) {
            return isTrue(stmt.asDoStmt().getCondition()) && !hasBreak(stmt);
        }
        if (stmt.isForStmt()) {
            return stmt.asForStmt().getCompare().map(Reachability::isTrue).orElse(true) && !hasBreak(stmt);
        }
        if (stmt.isLabeledStmt()) {
            return isEnd(stmt.asLabeledStmt().getStatement()) && !hasBreak(stmt);
        }
        if (stmt.isSwitchStmt()) {
            return isEnd(stmt.asSwitchStmt());
        }
        return false;
    }

    private static boolean isEnd(SwitchStmt switchStmt) {
        NodeList<SwitchEntry> entries = switchStmt.getEntries();
        // A switch with patterns covers everything, or javac refuses it.
        boolean coversAll = entries.stream().anyMatch(entry -> entry.isDefault() || entry.getLabels().isEmpty()
                                                               || entry.getLabels().stream().anyMatch(Expression::isPatternExpr));
        if (!coversAll || hasBreak(switchStmt)) {
            return false;
        }
        boolean hasGroups = entries.get(0).getType() == SwitchEntry.Type.STATEMENT_GROUP;
        return hasGroups // the others fall through to the last one
               ? hasEnd(entries.get(entries.size() - 1).getStatements())
               : entries.stream().allMatch(entry -> hasEnd(entry.getStatements()));
    }

    private static boolean hasEnd(NodeList<Statement> stmts) {
        return !stmts.isEmpty() && isEnd(stmts.get(stmts.size() - 1));
    }

    private static boolean isTrue(Expression condition) {
        return condition.isBooleanLiteralExpr() && condition.asBooleanLiteralExpr().getValue();
    }

    /** Whether there is a break inside the loop, switch or labeled statement that leaves it. */
    private static boolean hasBreak(Statement target) {
        return target.findFirst(BreakStmt.class, breakStmt -> targetOf(breakStmt) == target).isPresent();
    }

    /** The loop, switch or labeled statement that a break leaves, or null if there is none. */
    static Node targetOf(BreakStmt breakStmt) {
        String label = breakStmt.getLabel().map(SimpleName::getIdentifier).orElse(null);
        Node   node  = breakStmt.getParentNode().orElse(null);
        while (node != null) {
            boolean isLeft = label != null
                             ? node instanceof LabeledStmt labeled && labeled.getLabel().getIdentifier().equals(label)
                             : node instanceof WhileStmt || node instanceof DoStmt
                               || node instanceof ForStmt || node instanceof ForEachStmt
                               || node instanceof SwitchStmt;
            if (isLeft) {
                return node;
            }
            node = node.getParentNode().orElse(null);
        }
        return null;
    }
}
