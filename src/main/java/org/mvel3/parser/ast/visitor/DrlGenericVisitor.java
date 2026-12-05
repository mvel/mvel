package org.mvel3.parser.ast.visitor;

import org.mvel3.parser.ast.visitor.MvelGenericVisitor;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public interface DrlGenericVisitor<R, A> extends MvelGenericVisitor<R, A> {

    R visit(RuleBody n, A arg);

    R visit(RuleConsequence n, A arg);

    R visit(RuleDeclaration n, A arg);

    R visit(RuleJoinedPatterns n, A arg);

    R visit(RulePattern n, A arg);
}
