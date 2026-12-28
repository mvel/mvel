package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import org.mvel3.parser.ast.metamodel.LocalEnumDeclarationStmtMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;

import static com.github.javaparser.utils.Utils.assertNotNull;

/**
 * An enum that is declared among the statements of a block, as Java allows since version 16. JavaParser has such a
 * statement for a class and for a record, but none for an enum.
 */
public class LocalEnumDeclarationStmt extends Statement {

    private EnumDeclaration enumDeclaration;

    @AllFieldsConstructor
    public LocalEnumDeclarationStmt(EnumDeclaration enumDeclaration) {
        this(null, enumDeclaration);
    }

    public LocalEnumDeclarationStmt(TokenRange tokenRange, EnumDeclaration enumDeclaration) {
        super(tokenRange);
        setEnumDeclaration(enumDeclaration);
        customInitialization();
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionAcceptGenerator")
    public <R, A> R accept(final GenericVisitor<R, A> v, final A arg) {
        return v.visitExtensionNode(this, arg);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionAcceptGenerator")
    public <A> void accept(final VoidVisitor<A> v, final A arg) {
        v.visitExtensionNode(this, arg);
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public EnumDeclaration getEnumDeclaration() {
        return enumDeclaration;
    }

    @Generated("org.mvel3.generator.ExtensionPropertyGenerator")
    public LocalEnumDeclarationStmt setEnumDeclaration(final EnumDeclaration enumDeclaration) {
        assertNotNull(enumDeclaration);
        if (enumDeclaration == this.enumDeclaration) {
            return this;
        }
        notifyPropertyChange(ObservableProperty.CLASS_DECLARATION, this.enumDeclaration, enumDeclaration);
        if (this.enumDeclaration != null)
            this.enumDeclaration.setParentNode(null);
        this.enumDeclaration = enumDeclaration;
        setAsParentNodeOf(enumDeclaration);
        return this;
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        if (node == enumDeclaration) {
            setEnumDeclaration((EnumDeclaration) replacementNode);
            return true;
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public LocalEnumDeclarationStmt clone() {
        return (LocalEnumDeclarationStmt) accept(CloneVisitor.create(), null);
    }

    @Override
    @Generated("org.mvel3.generator.ExtensionNodeMethodsGenerator")
    public LocalEnumDeclarationStmtMetaModel getMetaModel() {
        return MvelMetaModel.localEnumDeclarationStmtMetaModel;
    }
}
