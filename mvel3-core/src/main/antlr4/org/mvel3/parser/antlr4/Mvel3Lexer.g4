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
PATH_NAV     : './';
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

