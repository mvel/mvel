---
layout: post
title: "When Two Operators Claim the Same Characters"
date: 2026-12-25
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [antlr, lexer, oopath, comments, grammar]
---

# When Two Operators Claim the Same Characters

MVEL3's OOPath operator `./` and Java's block comment syntax `/* ... */` share a character sequence. When you write `foo./*Hey!*/name`, the lexer sees `./` as a two-character PATH_NAV token — longest match wins — and swallows the `/` before COMMENT can try `/*Hey!*/`. The expression breaks.

The obvious fix — a semantic predicate that blocks PATH_NAV when followed by `*` — broke OOPath wildcard patterns like `org./*/*/<Employee>`. The `*` after `./` is a legitimate wildcard token in OOPath graph patterns, and the predicate couldn't tell it apart from the `*` in `/*`.

I tried removing PATH_NAV entirely and handling `./` as two parser tokens (DOT + DIV). That failed for a different reason: the COMMENT rule `'/*' .*? '*/'` matched `/*/*/` as a valid block comment (content `/`), consuming the wildcards and separators OOPath needed.

The ambiguity is structural, not implementational. `/*/*/` is simultaneously a valid block comment and valid OOPath tokens. No reordering of lexer rules or parser alternatives resolves it.

The fix came from the grammar itself. After a wildcard `*` in an `ooPathSegment`, only six characters can follow: the quantifiers `* + ? {`, a predicate `[`, or a path separator `/`. Everything else — letters, digits, spaces, punctuation — is block comment content. A semantic predicate on PATH_NAV checks LA(2) against this FIRST set:

```
PATH_NAV : './' {
    _input.LA(1) != '/' &&
    (_input.LA(1) != '*' ||
     _input.LA(2) == '/' ||
     (_input.LA(2) == '*' && _input.LA(3) != '/') ||
     _input.LA(2) == '+' || _input.LA(2) == '?' ||
     _input.LA(2) == '{' || _input.LA(2) == '[')
}?;
```

The `LA(3)` refinement handles `/**/` specifically — an empty block comment that's also wildcard + Kleene star. The predicate rejects PATH_NAV for `/**/` (treating it as a comment), since OOPath Kleene before a separator can use `*{0,}` or the `..` sugar instead.

One tension remains: comment content that starts with an OOPath follow-set character (`/*+*/`, `/*[*/`) still triggers PATH_NAV. These are vanishingly rare comment patterns — I haven't seen one in real code. The workaround in every remaining case is a single space: `foo. /*comment*/name`.

What I find satisfying about this fix is that it's derived from the grammar, not invented as a heuristic. The FIRST set IS the discriminator — it's the smallest set of characters that distinguishes "this `*` is a token boundary" from "this `*` is comment content." The predicate is as tight as the grammar allows.
