package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public class DrlHashCodeVisitor extends MvelHashCodeVisitor implements DrlGenericVisitor<Integer, Void> {
    @Override
    public <N extends Node> Integer visitExtensionNode(N n, Void arg) {
        if (n instanceof RuleBody) {return visit((RuleBody) n, arg);}
        if (n instanceof RuleConsequence) {return visit((RuleConsequence) n, arg);}
        if (n instanceof RuleDeclaration) {return visit((RuleDeclaration) n, arg);}
        if (n instanceof RuleJoinedPatterns) {return visit((RuleJoinedPatterns) n, arg);}
        if (n instanceof RulePattern) {return visit((RulePattern) n, arg);}
        return super.visitExtensionNode(n, arg);
    }


    @Override()
    public Integer visit(RuleBody n, Void arg) {
        return (n.getItems().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(RuleConsequence n, Void arg) {
        return (n.getStatement().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(RuleDeclaration n, Void arg) {
        return (n.getRuleBody().accept(this, arg)) * 31 + (n.getMembers().accept(this, arg)) * 31 + (n.getModifiers().accept(this, arg)) * 31 + (n.getName().accept(this, arg)) * 31 + (n.getAnnotations().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(RuleJoinedPatterns n, Void arg) {
        return (n.getItems().accept(this, arg)) * 31 + (n.getType().hashCode()) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }

    @Override()
    public Integer visit(RulePattern n, Void arg) {
        return (n.getBind().accept(this, arg)) * 31 + (n.getExpr().accept(this, arg)) * 31 + (n.getType().accept(this, arg)) * 31 + (n.getComment().isPresent() ? n.getComment().get().accept(this, arg) : 0);
    }
}
