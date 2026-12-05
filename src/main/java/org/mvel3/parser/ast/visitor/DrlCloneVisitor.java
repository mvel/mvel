package org.mvel3.parser.ast.visitor;

import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.comments.Comment;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.visitor.Visitable;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleItem;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;

public class DrlCloneVisitor extends MvelCloneVisitor implements DrlGenericVisitor<Visitable, Object> {
    @Override
    public <N extends Node> Visitable visitExtensionNode(N n, Object arg) {
        if (n instanceof RuleBody) {return visit((RuleBody) n, arg);}
        if (n instanceof RuleConsequence) {return visit((RuleConsequence) n, arg);}
        if (n instanceof RuleDeclaration) {return visit((RuleDeclaration) n, arg);}
        if (n instanceof RuleJoinedPatterns) {return visit((RuleJoinedPatterns) n, arg);}
        if (n instanceof RulePattern) {return visit((RulePattern) n, arg);}
        return super.visitExtensionNode(n, arg);
    }


    @Override()
    public Visitable visit(RuleBody n, Object arg) {
        NodeList<RuleItem> items = cloneList(n.getItems(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        RuleBody r = new RuleBody(n.getTokenRange().orElse(null), items);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(RuleConsequence n, Object arg) {
        Statement statement = cloneNode(n.getStatement(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        RuleConsequence r = new RuleConsequence(n.getTokenRange().orElse(null), statement);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(RuleDeclaration n, Object arg) {
        RuleBody ruleBody = cloneNode(n.getRuleBody(), arg);
        NodeList<BodyDeclaration<?>> members = cloneList(n.getMembers(), arg);
        NodeList<Modifier> modifiers = cloneList(n.getModifiers(), arg);
        SimpleName name = cloneNode(n.getName(), arg);
        NodeList<AnnotationExpr> annotations = cloneList(n.getAnnotations(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        RuleDeclaration r = new RuleDeclaration(n.getTokenRange().orElse(null), modifiers, annotations, name, members, ruleBody);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(RuleJoinedPatterns n, Object arg) {
        NodeList<RuleItem> items = cloneList(n.getItems(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        RuleJoinedPatterns r = new RuleJoinedPatterns(n.getTokenRange().orElse(null), n.getType(), items);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }

    @Override()
    public Visitable visit(RulePattern n, Object arg) {
        SimpleName bind = cloneNode(n.getBind(), arg);
        OOPathExpr expr = cloneNode(n.getExpr(), arg);
        SimpleName type = cloneNode(n.getType(), arg);
        Comment comment = cloneNode(n.getComment(), arg);
        RulePattern r = new RulePattern(n.getTokenRange().orElse(null), type, bind, expr);
        r.setComment(comment);
        n.getOrphanComments().stream().map(Comment::clone).forEach(r::addOrphanComment);
        copyData(n, r);
        return r;
    }
}
