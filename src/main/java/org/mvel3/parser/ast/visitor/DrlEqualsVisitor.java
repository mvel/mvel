package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.visitor.Visitable;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public class DrlEqualsVisitor extends MvelEqualsVisitor implements DrlGenericVisitor<Boolean, Visitable> {
    @Override
    public <N extends Node> Boolean visitExtensionNode(N n, Visitable arg) {
        if (n instanceof RuleBody) {return visit((RuleBody) n, arg);}
        if (n instanceof RuleConsequence) {return visit((RuleConsequence) n, arg);}
        if (n instanceof RuleDeclaration) {return visit((RuleDeclaration) n, arg);}
        if (n instanceof RuleJoinedPatterns) {return visit((RuleJoinedPatterns) n, arg);}
        if (n instanceof RulePattern) {return visit((RulePattern) n, arg);}
        return super.visitExtensionNode(n, arg);
    }


    @Override()
    public Boolean visit(RuleBody n, Visitable arg) {
        final RuleBody n2 = (RuleBody) arg;
        if (!nodesEquals(n.getItems(), n2.getItems()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(RuleConsequence n, Visitable arg) {
        final RuleConsequence n2 = (RuleConsequence) arg;
        if (!nodeEquals(n.getStatement(), n2.getStatement()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(RuleDeclaration n, Visitable arg) {
        final RuleDeclaration n2 = (RuleDeclaration) arg;
        if (!nodeEquals(n.getRuleBody(), n2.getRuleBody()))
            return false;
        if (!nodesEquals(n.getMembers(), n2.getMembers()))
            return false;
        if (!nodesEquals(n.getModifiers(), n2.getModifiers()))
            return false;
        if (!nodeEquals(n.getName(), n2.getName()))
            return false;
        if (!nodesEquals(n.getAnnotations(), n2.getAnnotations()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(RuleJoinedPatterns n, Visitable arg) {
        final RuleJoinedPatterns n2 = (RuleJoinedPatterns) arg;
        if (!nodesEquals(n.getItems(), n2.getItems()))
            return false;
        if (!objEquals(n.getType(), n2.getType()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }

    @Override()
    public Boolean visit(RulePattern n, Visitable arg) {
        final RulePattern n2 = (RulePattern) arg;
        if (!nodeEquals(n.getBind(), n2.getBind()))
            return false;
        if (!nodeEquals(n.getExpr(), n2.getExpr()))
            return false;
        if (!nodeEquals(n.getType(), n2.getType()))
            return false;
        if (!nodeEquals(n.getComment(), n2.getComment()))
            return false;
        return true;
    }
}
