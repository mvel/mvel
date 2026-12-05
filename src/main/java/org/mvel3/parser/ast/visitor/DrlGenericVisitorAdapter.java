package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Node;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public class DrlGenericVisitorAdapter<R, A> extends MvelGenericVisitorAdapter<R, A> implements DrlGenericVisitor<R, A> {
    @Override
    public <N extends Node> R visitExtensionNode(N n, A arg) {
        if (n instanceof RuleBody) {return visit((RuleBody) n, arg);}
        if (n instanceof RuleConsequence) {return visit((RuleConsequence) n, arg);}
        if (n instanceof RuleDeclaration) {return visit((RuleDeclaration) n, arg);}
        if (n instanceof RuleJoinedPatterns) {return visit((RuleJoinedPatterns) n, arg);}
        if (n instanceof RulePattern) {return visit((RulePattern) n, arg);}
        return super.visitExtensionNode(n, arg);
    }


    @Override()
    public R visit(RuleBody n, A arg) {
        R result;
        {
            result = n.getItems().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(RuleConsequence n, A arg) {
        R result;
        {
            result = n.getStatement().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(RuleDeclaration n, A arg) {
        R result;
        {
            result = n.getRuleBody().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getMembers().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getModifiers().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getName().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getAnnotations().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(RuleJoinedPatterns n, A arg) {
        R result;
        {
            result = n.getItems().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }

    @Override()
    public R visit(RulePattern n, A arg) {
        R result;
        {
            result = n.getBind().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getExpr().accept(this, arg);
            if (result != null)
                return result;
        }
        {
            result = n.getType().accept(this, arg);
            if (result != null)
                return result;
        }
        if (n.getComment().isPresent()) {
            result = n.getComment().get().accept(this, arg);
            if (result != null)
                return result;
        }
        return null;
    }
}
