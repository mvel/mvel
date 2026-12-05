package org.mvel3.parser.ast.visitor;

import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public abstract class DrlVoidVisitorWithDefaults<A> extends MvelVoidVisitorWithDefaults<A> implements DrlVoidVisitor<A> {

    @Override()
    public void visit(RuleBody n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(RuleConsequence n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(RuleDeclaration n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(RuleJoinedPatterns n, A arg) {
        defaultAction(n, arg);
    }

    @Override()
    public void visit(RulePattern n, A arg) {
        defaultAction(n, arg);
    }
}
