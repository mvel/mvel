package org.mvel3.parser.antlr4;

import com.github.javaparser.Position;
import com.github.javaparser.Range;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.comments.BlockComment;
import com.github.javaparser.ast.comments.Comment;
import com.github.javaparser.ast.comments.LineComment;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Token;

/**
 * Extracts comments from ANTLR4's hidden channel and attaches them
 * as orphan comments to the nearest JavaParser AST node by position.
 */
final class CommentAttacher {

    private CommentAttacher() {
    }

    static void attachComments(Node root, CommonTokenStream tokens) {
        tokens.fill();

        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.getChannel() == Token.DEFAULT_CHANNEL) continue;
            if (token.getType() == Token.EOF) continue;

            String text = token.getText();
            Comment comment = createComment(text);
            if (comment == null) continue;

            Position begin = new Position(token.getLine(), token.getCharPositionInLine() + 1);
            int endLine = token.getLine();
            int endCol = token.getCharPositionInLine() + text.length();
            long newlines = text.chars().filter(c -> c == '\n').count();
            if (newlines > 0) {
                endLine += (int) newlines;
                endCol = text.length() - text.lastIndexOf('\n') - 1;
            }
            comment.setRange(new Range(begin, new Position(endLine, endCol)));

            attachToDeepest(root, comment, begin);
        }
    }

    private static Comment createComment(String text) {
        if (text.startsWith("///")) {
            return new LineComment(text.substring(3));
        } else if (text.startsWith("//")) {
            return new LineComment(text.substring(2));
        } else if (text.startsWith("/*")) {
            return new BlockComment(text.substring(2, text.length() - 2));
        }
        return null;
    }

    private static void attachToDeepest(Node node, Comment comment, Position pos) {
        for (Node child : node.getChildNodes()) {
            if (child.getRange().isPresent() && child.getRange().get().contains(pos)) {
                attachToDeepest(child, comment, pos);
                return;
            }
        }
        node.addOrphanComment(comment);
    }
}
