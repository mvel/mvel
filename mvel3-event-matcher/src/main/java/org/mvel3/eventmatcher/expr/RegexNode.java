package org.mvel3.eventmatcher.expr;

import org.mvel3.eventmatcher.alpha.AlphaNode;

import java.util.Set;
import java.util.regex.Pattern;

public class RegexNode<R> implements AlphaNode<R> {

    private final Pattern pattern;
    private final R       rule;
    private final int     ruleIndex;

    public RegexNode(String regex, R rule, int ruleIndex) {
        this.pattern   = Pattern.compile(regex);
        this.rule      = rule;
        this.ruleIndex = ruleIndex;
    }

    @Override
    public Set<R> evaluate(Object value) {
        if (value == null) {return Set.of();}
        if (pattern.matcher(String.valueOf(value)).matches()) {
            return Set.of(rule);
        }
        return Set.of();
    }

    @Override
    public R getRule() {
        return rule;
    }

    @Override
    public int getRuleIndex() {
        return ruleIndex;
    }

    @Override
    public boolean test(Object value) {
        if (value == null) {return false;}
        return pattern.matcher(String.valueOf(value)).matches();
    }

}
