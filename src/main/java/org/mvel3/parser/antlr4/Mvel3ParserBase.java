package org.mvel3.parser.antlr4;

import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

import java.util.List;

public abstract class Mvel3ParserBase extends Parser {

    public Mvel3ParserBase(TokenStream input) {
        super(input);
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
        var la = this._input.LA(1);
        switch (la) {
            case Mvel3Parser.IDENTIFIER:
            case Mvel3Parser.MODULE:
            case Mvel3Parser.OPEN:
            case Mvel3Parser.REQUIRES:
            case Mvel3Parser.EXPORTS:
            case Mvel3Parser.OPENS:
            case Mvel3Parser.TO:
            case Mvel3Parser.USES:
            case Mvel3Parser.PROVIDES:
            case Mvel3Parser.WHEN:
            case Mvel3Parser.WITH:
            case Mvel3Parser.TRANSITIVE:
            case Mvel3Parser.YIELD:
            case Mvel3Parser.SEALED:
            case Mvel3Parser.PERMITS:
            case Mvel3Parser.RECORD:
            case Mvel3Parser.VAR:
                break;
            default:
                return true;
        }
        var la2 = this._input.LA(2);
        if (la2 != Mvel3Parser.ASSIGN) return true;
        return false;
    }
}
