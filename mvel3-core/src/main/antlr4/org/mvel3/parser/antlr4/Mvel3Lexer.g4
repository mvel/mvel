// MVEL3 Lexer - extends Java lexer with MVEL-specific tokens

lexer grammar Mvel3Lexer;

import JavaLexer;

// MVEL-specific keywords and operators
IN        : 'in';
CONTAINS  : 'contains';
MATCHES   : 'matches';
SOUNDSLIKE: 'soundslike';
STRSIM    : 'strsim';
FOREACH   : 'foreach';
MODIFY    : 'modify';
WITH      : 'with';

// MVEL-specific operators
POWER     : '**';
HASH      : '#';
QUESTION_DOT : '?.';
ELVIS        : '?:';
EXCL_DOT     : '!.';
// PATH_NAV vs block comments: OOPath's './' operator creates a lexer-level tension
// with Java's block comment syntax '/* ... */'. When the lexer sees './*', PATH_NAV
// ('./', 2 chars) wins over DOT ('.', 1 char) by longest match, consuming the '/'
// that COMMENT needs. This breaks expressions like foo./*Hey!*/name where the user
// intended a block comment between dot and property name.
//
// The predicate resolves this using the grammar's FIRST set for what can follow a
// wildcard '*' in an ooPathSegment:
//
//   ooPathSegment : MUL graphPatternQuantifier? ('[' expression ']')? ;
//   graphPatternQuantifier : MUL | ADD | QUESTION | LBRACE ... ;
//
// Valid chars after '*' in OOPath:  / + ? { [
// Anything else after './*' (letters, digits, spaces, punctuation) indicates block
// comment content, so PATH_NAV yields to DOT and COMMENT matches on the hidden channel.
//
// Special case for '**': LA(2)='*' is accepted ONLY when LA(3)!='/' — this prevents
// '/**/' from being consumed as OOPath wildcard+Kleene, since '/**/' is also a valid
// empty block comment (and a far more common intent). OOPath Kleene before a separator
// uses the bounded quantifier form '*{0,}' or the '..' sugar instead.
//
// Remaining edge cases where PATH_NAV wins over comments: './*' followed by a char
// in the OOPath follow set (+, ?, {, [, /) where that char also happens to be comment
// content (e.g. '/*+*/') — these are vanishingly rare comment patterns.
PATH_NAV     : './' { _input.LA(1) != '/' && (_input.LA(1) != '*' || _input.LA(2) == '/' || (_input.LA(2) == '*' && _input.LA(3) != '/') || _input.LA(2) == '+' || _input.LA(2) == '?' || _input.LA(2) == '{' || _input.LA(2) == '[') }?;
PLUS_MINUS : '±';

// Range operators (longer match first)
RANGE_EXCL : '..<';
RANGE      : '..';
STEP       : 'step';
DOLLAR     : '$';

// Override FLOAT_LITERAL to prevent '1.' from matching as a float,
// which would break range expressions like '1..10'.
// Users must write '1.0' instead of '1.' for float literals.
FLOAT_LITERAL
    : Digits '.' Digits ExponentPart? [fFdD]?
    | Digits '.' ExponentPart [fFdD]?
    | Digits '.' [fFdD]
    | '.' Digits ExponentPart? [fFdD]?
    | Digits ExponentPart [fFdD]?
    | Digits [fFdD]
    ;

// MVEL-specific literals (defined to avoid conflicts with imported tokens)
// BigDecimal literals with 'B' suffix
BigDecimalLiteral
    : ('0' | [1-9] (Digits? | '_'+ Digits)) [bB]
    | ((Digits '.' Digits? | '.' Digits) ExponentPart? | Digits ExponentPart) [bB]
    ;

// BigInteger literals with 'I' suffix  
BigIntegerLiteral
    : ('0' | [1-9] (Digits? | '_'+ Digits)) [iI]
    ;

