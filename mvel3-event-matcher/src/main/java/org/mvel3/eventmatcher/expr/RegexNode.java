package org.mvel3.eventmatcher.expr;

import org.mvel3.eventmatcher.alpha.AlphaNode;

import java.util.Set;
import java.util.regex.Pattern;

public class RegexNode<R> implements AlphaNode<R> {

    private final Pattern pattern;
    private final R rule;

    public RegexNode(String regex, R rule) {
        this.pattern = Pattern.compile(regex);
        this.rule = rule;
    }

    @Override
    public Set<R> evaluate(Object value) {
        if (value == null) return Set.of();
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
    public boolean test(Object value) {
        if (value == null) {return false;}
        return pattern.matcher(String.valueOf(value)).matches();
    }

}
