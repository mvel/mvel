package org.mvel3.parser.ast.visitor;

import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public abstract class DrlGenericVisitorWithDefaults<R, A> extends MvelGenericVisitorWithDefaults<R, A> implements DrlGenericVisitor<R, A> {

    @Override()
    public R visit(RuleBody n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(RuleConsequence n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(RuleDeclaration n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(RuleJoinedPatterns n, A arg) {
        return defaultAction(n, arg);
    }

    @Override()
    public R visit(RulePattern n, A arg) {
        return defaultAction(n, arg);
    }
}
