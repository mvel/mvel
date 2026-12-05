package org.mvel3.parser.ast.visitor;

import org.mvel3.parser.ast.visitor.MvelVoidVisitor;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public interface DrlVoidVisitor<A> extends MvelVoidVisitor<A> {

    void visit(RuleBody n, A arg);

    void visit(RuleConsequence n, A arg);

    void visit(RuleDeclaration n, A arg);

    void visit(RuleJoinedPatterns n, A arg);

    void visit(RulePattern n, A arg);
}
