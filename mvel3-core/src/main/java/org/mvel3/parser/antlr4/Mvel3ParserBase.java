package org.mvel3.parser.antlr4;

import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;

import java.util.List;
import java.util.function.Predicate;

public abstract class Mvel3ParserBase extends Parser {

    private Predicate<String> isOperator = name -> false;

    public Mvel3ParserBase(TokenStream input) {
        super(input);
    }

    /** Sets which names are operators, as near in <code>a near b</code>. By default, none is. */
    public void setOperators(Predicate<String> isOperator) {
        this.isOperator = isOperator;
    }

    /**
     * Whether the parentheses that follow are an expression. <code>(Integer) o + 1</code> can be read as a cast of o, or
     * as an operator with the name o between <code>(Integer)</code> and <code>+1</code>. It is a cast if the name in the
     * parentheses is one of a type, going by its capital letter, and no operator has the name behind them.
     */
    protected boolean isNotCastOfName() {
        if (_input.LA(1) != Mvel3Parser.LPAREN) {return true;}
        int   next = 2;
        Token name = _input.LT(next++);
        while (_input.LA(next) == Mvel3Parser.DOT || _input.LA(next) == Mvel3Parser.BITAND) {
            if (_input.LA(next) == Mvel3Parser.BITAND && !isTypeName(name)) {return true;}
            name = _input.LT(next + 1);
            next += 2;
        }
        if (!isTypeName(name) || _input.LA(next) != Mvel3Parser.RPAREN) {return true;}
        Token operand = _input.LT(next + 1);
        return switch (operand.getType()) {
            case Mvel3Parser.CONTAINS, Mvel3Parser.MATCHES, Mvel3Parser.SOUNDSLIKE, Mvel3Parser.STRSIM,
                 Mvel3Parser.FOREACH, Mvel3Parser.IN -> true;
            default -> !isName(operand) || isOperator.test(operand.getText());
        };
    }

    private static boolean isTypeName(Token token) {
        return isName(token) && Character.isUpperCase(token.getText().charAt(0));
    }

    /** Includes the words that are keywords in some places only, such as record. */
    private static boolean isName(Token token) {
        return token.getType() == Mvel3Parser.IDENTIFIER || isContextualKeyword(token.getType());
    }

    private static boolean isContextualKeyword(int type) {
        return switch (type) {
            case Mvel3Parser.MODULE, Mvel3Parser.OPEN, Mvel3Parser.REQUIRES, Mvel3Parser.EXPORTS, Mvel3Parser.OPENS,
                 Mvel3Parser.TO, Mvel3Parser.USES, Mvel3Parser.PROVIDES, Mvel3Parser.WHEN, Mvel3Parser.WITH,
                 Mvel3Parser.TRANSITIVE, Mvel3Parser.YIELD, Mvel3Parser.SEALED, Mvel3Parser.PERMITS,
                 Mvel3Parser.RECORD, Mvel3Parser.VAR -> true;
            default -> false;
        };
    }

    public boolean DoLastRecordComponent() {
        var ctx = this.getContext();
        if (!(ctx instanceof Mvel3Parser.RecordComponentListContext)) {
            return true;
        }

        Mvel3Parser.RecordComponentListContext tctx = (Mvel3Parser.RecordComponentListContext) ctx;
        List<Mvel3Parser.RecordComponentContext> rcs = tctx.recordComponent();
        if (rcs.isEmpty()) return true;

        int count = rcs.size();
        for (int c = 0; c < count; ++c) {
            Mvel3Parser.RecordComponentContext rc = rcs.get(c);
            if (rc.ELLIPSIS() != null && c + 1 < count)
                return false;
        }
        return true;
    }

    public boolean IsNotIdentifierAssign() {
        if (!isName(this._input.LT(1))) return true;
        var la2 = this._input.LA(2);
        if (la2 != Mvel3Parser.ASSIGN) return true;
        return false;
    }
}
