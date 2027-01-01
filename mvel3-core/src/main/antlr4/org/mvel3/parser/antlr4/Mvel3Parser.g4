// MVEL3 Parser - minimal MVEL expression parser

parser grammar Mvel3Parser;

import JavaParser; // Import Java parser for basic types and structures

options {
    tokenVocab = Mvel3Lexer;
    superClass = Mvel3ParserBase;
}

// Start rule for MVEL expressions
mvelStart
    : block EOF
    | blockStatement+ EOF
    | mvelExpression SEMI? EOF
    ;

// Start rule for REPL snippets — accepts imports and top-level methods
// that mvelStart does not, keeping file-mode parsing unchanged
replSnippet
    : importDeclaration EOF
    | methodDeclaration EOF
    | blockStatement+ EOF
    | mvelExpression SEMI? EOF
    ;

// MVEL expression - start with simple expression support
mvelExpression
    : expression
    ;

// Override literal to include MVEL-specific BigDecimal and BigInteger literals
literal
    : DECIMAL_LITERAL
    | HEX_LITERAL
    | OCT_LITERAL
    | BINARY_LITERAL
    | FLOAT_LITERAL
    | HEX_FLOAT_LITERAL
    | BOOL_LITERAL
    | CHAR_LITERAL
    | STRING_LITERAL
    | TEXT_BLOCK
    | NULL_LITERAL
    | BigDecimalLiteral
    | BigIntegerLiteral
    ;

// MVEL list/map/iterable literal expressions
listCreationLiteral
    : '[' (listElement (',' listElement)*)? ']'
    ;

listElement
    : expression
    ;

mapCreationLiteral
    : '[' ':' ']'  // empty map syntax [:]
    | '[' mapEntry (',' mapEntry)* ']'
    ;

mapEntry
    : expression ':' expression
    ;

iterableCreationLiteral
    : '{' (expression (',' expression)*)? '}'
    ;

// Override expression to add MVEL-specific inline cast syntax at expression level with suffix
expression
    // Expression order in accordance with https://introcs.cs.princeton.edu/java/11precedence/
    // Level 16, Primary, array and member access
    : (DECIMAL_LITERAL | FLOAT_LITERAL) identifier                  #BareSuffixExpression
    | DOLLAR                                                        #EndPositionExpression
    // In (Integer) o + 1 the parentheses are a cast, unless o is a named operator
    | {isNotCastOfName()}? primary                                  #PrimaryExpression
    | '(' expression ',' expression (',' expression)* ')'           #TupleExpression
    | listCreationLiteral                                           #ListCreationLiteralExpression
    | mapCreationLiteral                                            #MapCreationLiteralExpression
    | iterableCreationLiteral                                      #IterableCreationLiteralExpression
    // MVEL bracket-slice expressions (must precede SquareBracketExpression)
    | expression '[' expression RANGE ']'                              #SlicePostfixExpression
    | expression '[' RANGE expression (STEP expression)? ']'           #SlicePrefixExpression
    | expression '[' RANGE_EXCL expression (STEP expression)? ']'      #SlicePrefixExclExpression
    | expression '[' RANGE (STEP expression)? ']'                      #SliceFullExpression
    | expression '[' expression ']'                                 #SquareBracketExpression

    // MVEL compact with expression: t{prop = val, ...}
    | identifier '{' compactWithAssignment (',' compactWithAssignment)* '}'  #CompactWithExpression

    // Mvel 3
    | expression HASH typeType HASH (identifier arguments? | '[' expression ']')? #InlineCastExpression
    | expression HASH qualifiedHashTag                              #HashTagExpression

    // MVEL null-safe operator
    | expression QUESTION_DOT typeArguments? identifier arguments?  #NullSafeExpression
    // MVEL non-null assertion operator
    | expression EXCL_DOT typeArguments? identifier arguments?      #NullAssertExpression

    | expression bop = '.' (
        identifier
        | methodCall
        | THIS
        | NEW nonWildcardTypeArguments? innerCreator
        | SUPER superSuffix
        | explicitGenericInvocation
    )                                                               #MemberReferenceExpression
    // Method calls and method references are part of primary, and hence level 16 precedence
    | methodCall                                                    #MethodCallExpression
    | expression '::' typeArguments? identifier                     #MethodReferenceExpression
    | typeType '::' (typeArguments? identifier | NEW)               #MethodReferenceExpression
    | classType '::' typeArguments? NEW                             #MethodReferenceExpression

    // OOPath navigation (MVEL extension)
    | expression PATH_NAV ooPathSegment ('/' ooPathSegment)*        #OoPathNavigationExpression

    // Java17
    | switchExpression                                              #ExpressionSwitch

    // MVEL structural pattern matching
    | {_input.LT(1).getType() == MATCH_KW}? matchExpression         #MatchExpressionAlt

    // Level 15 Post-increment/decrement operators
    | expression postfix = ('++' | '--')                            #PostIncrementDecrementOperatorExpression

    // Level 14, Unary operators
    | prefix = ('+' | '-' | '++' | '--' | '~' | '!') expression     #UnaryOperatorExpression
    // From-end index operator (MVEL extension)
    | prefix = CARET expression                                      #FromEndExpression

    // Level 13 Cast and object creation
    | '(' annotation* typeType ('&' typeType)* ')' expression       #CastExpression
    | NEW creator                                                   #ObjectCreationExpression

    // Level 12 to 1, Remaining operators
    // Level 12.5, Power operator (MVEL extension, higher precedence than multiplicative)
    // Right-associative to match mathematical convention: a**b**c = a**(b**c)
    | <assoc=right> expression POWER expression               #PowerExpression
    // Level 12, Multiplicative operators
    | expression bop = ('*' | '/' | '%') expression           #BinaryOperatorExpression
    // Level 11, Additive operators
    | expression bop = ('+' | '-') expression                 #BinaryOperatorExpression
    // Level 10.5, Uncertainty operator (MVEL extension, lower precedence than additive)
    | expression PLUS_MINUS expression                        #PlusMinusExpression
    // Level 10, Shift operators
    | expression ('<' '<' | '>' '>' '>' | '>' '>') expression #BinaryOperatorExpression
    // Level 9.5, Range operators (MVEL extension)
    | expression RANGE expression (STEP expression)?         #RangeExpression
    | expression RANGE_EXCL expression (STEP expression)?    #RangeExclExpression
    // Level 9, Relational operators
    | expression bop = ('<=' | '>=' | '>' | '<') expression   #BinaryOperatorExpression
    | expression bop = INSTANCEOF (pattern | typeType)        #InstanceOfOperatorExpression
    // Level 8.5, Named infix operators (crisp and imperfect)
    | expression '~'? infixIdentifier ('(' expressionList? ')')? expression  #InfixOperatorExpression
    // Level 8.5, Imperfect symbolic operators
    | expression '~' bop = ('==' | '!=' | '<=' | '>=' | '>' | '<') ('(' expressionList? ')')? expression  #ImperfectOperatorExpression
    // Level 8, Equality Operators
    | expression bop = ('==' | '!=') expression               #BinaryOperatorExpression
    // Level 7, Bitwise AND
    | expression bop = '&' expression                         #BinaryOperatorExpression
    // Level 6, Bitwise XOR
    | expression bop = '^' expression                         #BinaryOperatorExpression
    // Level 5, Bitwise OR
    | expression bop = '|' expression                         #BinaryOperatorExpression
    // Level 4, Logic AND
    | expression bop = '&&' expression                        #BinaryOperatorExpression
    // Level 3, Logic OR
    | expression bop = '||' expression                        #BinaryOperatorExpression
    // Level 2.5, Elvis (null-coalescing)
    | <assoc = right> expression ELVIS expression             #ElvisExpression
    // Level 2, Ternary
    | <assoc = right> expression bop = '?' expression ':' expression #TernaryExpression
    // Level 1, Assignment
    | <assoc = right> expression bop = (
        '='
        | '+='
        | '-='
        | '*='
        | '/='
        | '&='
        | '|='
        | '^='
        | '>>='
        | '>>>='
        | '<<='
        | '%='
    ) expression                                              #BinaryOperatorExpression

    // Level 0, Lambda Expression // Java8
    | lambdaExpression                                        #ExpressionLambda
    ;

// Override lambdaBody to read () -> { } as an empty block, as in Java, and not as an empty iterable
lambdaBody
    : block
    | expression
    ;

// Override statement to add MVEL-specific modify/with statements
statement
    : blockLabel = block
    | ASSERT expression (':' expression)? ';'
    | IF '(' expression ')' statement (ELSE statement)?
    | FOR '(' forControl ')' statement
    | WHILE '(' expression ')' statement
    | DO statement WHILE '(' expression ')' ';'
    | TRY block (catchClause+ finallyBlock? | finallyBlock)
    | TRY resourceSpecification block catchClause* finallyBlock?
    | SWITCH '(' expression ')' '{' switchBlockStatementGroup* switchLabel* '}'
    | SYNCHRONIZED '(' expression ')' block
    | RETURN expression? ';'
    | THROW expression ';'
    | BREAK identifier? ';'
    | CONTINUE identifier? ';'
    | YIELD expression ';' // Java17
    | SEMI
    | statementExpression = expression ';'
    | switchExpression ';'? // Java17
    | identifierLabel = identifier ':' statement
    | modifyStatement               // MVEL-specific modify statement
    | withStatement                 // MVEL-specific with statement
    ;

// MVEL-specific modify statement
modifyStatement
    : MODIFY LPAREN identifier RPAREN LBRACE (statement)* RBRACE
    ;

// MVEL-specific with statement
withStatement
    : WITH LPAREN expression RPAREN LBRACE (statement)* RBRACE
    ;

// MVEL-specific compact with expression: t{prop = val, ...}
compactWithAssignment
    : identifier '=' expression
    ;

// MVEL match expression — structural pattern matching
matchExpression
    : MATCH_KW '(' expression ')' '{' structuralPattern '}'
    ;

structuralPattern
    : '{' fieldPredicateList? '}' (WHERE expression)?
    ;

fieldPredicateList
    : fieldPredicate (',' fieldPredicate)* ','?
    ;

fieldPredicate
    : identifier ':' fieldPredicateValue
    | identifier ':' '{' fieldPredicateList? '}'
    ;

fieldPredicateValue
    : STRING_LITERAL ('|' STRING_LITERAL)*
    | PREFIX_KW '(' STRING_LITERAL ')'
    | MATCHES '(' STRING_LITERAL ')'
    | expression
    ;

// Override typeType to add tuple type, MVEL array type, and MVEL iterable type syntax
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType | mvelArrayType | mvelIterableType) (annotation* '[' ']')*
    ;

mvelArrayType
    : '[' typeType ']'
    ;

mvelIterableType
    : '{' typeType '+'? '}'
    ;

tupleType
    : '(' typeType ',' typeType (',' typeType)* ')'
    ;

// Override localVariableDeclaration to add tuple destructuring and var[]
localVariableDeclaration
    : variableModifier* (
        VAR '(' identifier (',' identifier)* ')' '=' expression
        | VAR '[' ']' identifier '=' expression
        | VAR identifier '=' expression
        | typeType variableDeclarators
      )
    ;

// Override formalParameters to accept one list only. The rule of JavaParser repeats the list, so that it can read
// more than two parameters in several ways.
formalParameters
    : '(' (
       ( receiverParameter | formalParameter ) (',' formalParameterList)?
    )? ')'
    ;

// Override block without any changes. Just for ANTLR plugin convenience. We may remove this later.
block
    : '{' blockStatement* '}'
    ;

// Identifier usable in infix operator position. Excludes STEP to avoid
// ambiguity with range step syntax (e.g. '1..10 step 2' must not parse
// as InfixOperatorExpression(10, step, 2)).
infixIdentifier
    : IDENTIFIER
    | MODULE
    | OPEN
    | REQUIRES
    | EXPORTS
    | OPENS
    | TO
    | USES
    | PROVIDES
    | WHEN
    | WITH
    | TRANSITIVE
    | YIELD
    | SEALED
    | PERMITS
    | RECORD
    | VAR
    | CONTAINS
    | MATCHES
    | SOUNDSLIKE
    | STRSIM
    | FOREACH
    | IN
    | WHERE
    | PREFIX_KW
    | MATCH_KW
    ;

// Override identifier to allow MVEL keyword tokens as method names.
// Mvel3Lexer defines CONTAINS, MATCHES, SOUNDSLIKE, STRSIM, FOREACH, IN
// and STEP as dedicated tokens. All are included here so they can be used as
// identifiers (method names, variable names) in any context. Without this
// override, a method call like list.contains("x") fails because the lexer
// emits CONTAINS instead of IDENTIFIER and the base rule does not accept it.
identifier
    : infixIdentifier
    | STEP
    ;

qualifiedHashTag
    : identifier ('.' identifier)* ('(' expressionList? ')')?
    ;

ooPathSegment
    : identifier graphPatternQuantifier ('[' expression ']')?   // type step with quantifier
    | LT identifier GT ('[' expression ']')?                    // selection step <Type>
    | MUL graphPatternQuantifier? ('[' expression ']')?         // wildcard step
    | '(' graphPatternAlternation ')' graphPatternQuantifier? ('[' expression ']')?  // group
    | RANGE_EXCL identifier GT ('[' expression ']')?             // .. sugar: ..<Type>[pred]
    | identifier ('[' expression ']')?                          // property access (existing)
    | '[' expression ']'                                        // predicate only (existing)
    ;

graphPatternAlternation
    : graphPatternSequence (BITOR graphPatternSequence)*
    ;

graphPatternSequence
    : graphPatternStep ('/' graphPatternStep)*
    ;

graphPatternStep
    : graphPatternAtom graphPatternQuantifier? ('[' expression ']')?
    ;

graphPatternAtom
    : LT identifier GT                     // selection (emit)
    | '(' graphPatternAlternation ')'      // nested group
    | identifier                           // type name
    | MUL                                  // wildcard
    ;

graphPatternQuantifier
    : MUL | ADD | QUESTION
    | LBRACE DECIMAL_LITERAL RBRACE
    | LBRACE DECIMAL_LITERAL ',' DECIMAL_LITERAL RBRACE
    ;

mvelCompilationUnit
    : compilationunit
    ;
