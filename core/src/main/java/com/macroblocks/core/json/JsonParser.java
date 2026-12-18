package com.macroblocks.core.json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Self-contained pure Java 8 RFC 8259 JSON parser (no external dependencies).
 */
public final class JsonParser {
    private static final int MAX_DEPTH = 256;

    private final String input;
    private int pos;
    private int line = 1;
    private int column = 1;

    private JsonParser(String input) {
        this.input = input;
    }

    public static JsonValue parse(String json) {
        if (json == null) {
            throw new JsonParseException("JSON input cannot be null", 1, 1);
        }
        JsonParser parser = new JsonParser(json);
        parser.skipWhitespace();
        JsonValue value = parser.parseValue(0);
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw parser.error("Unexpected trailing character '" + parser.peek() + "'");
        }
        return value;
    }

    private JsonValue parseValue(int depth) {
        if (depth > MAX_DEPTH) {
            throw error("JSON nesting exceeds maximum depth of " + MAX_DEPTH);
        }
        skipWhitespace();
        if (isAtEnd()) {
            throw error("Unexpected end of JSON input");
        }
        char c = peek();
        switch (c) {
            case '{':
                return parseObject(depth + 1);
            case '[':
                return parseArray(depth + 1);
            case '"':
                return JsonValue.ofString(parseString());
            case 't':
                expectLiteral("true");
                return JsonValue.ofBoolean(true);
            case 'f':
                expectLiteral("false");
                return JsonValue.ofBoolean(false);
            case 'n':
                expectLiteral("null");
                return JsonValue.NULL;
            default:
                if (c == '-' || (c >= '0' && c <= '9')) {
                    return parseNumber();
                }
                throw error("Unexpected character '" + c + "'");
        }
    }

    private JsonValue parseObject(int depth) {
        expectChar('{');
        skipWhitespace();
        Map<String, JsonValue> map = new LinkedHashMap<String, JsonValue>();
        if (match('}')) {
            return JsonValue.ofObject(map);
        }
        while (true) {
            skipWhitespace();
            if (isAtEnd() || peek() != '"') {
                throw error("Expected string key in JSON object");
            }
            String key = parseString();
            skipWhitespace();
            expectChar(':');
            JsonValue val = parseValue(depth);
            map.put(key, val);
            skipWhitespace();
            if (match(',')) {
                continue;
            }
            if (match('}')) {
                break;
            }
            throw error("Expected ',' or '}' in JSON object");
        }
        return JsonValue.ofObject(map);
    }

    private JsonValue parseArray(int depth) {
        expectChar('[');
        skipWhitespace();
        List<JsonValue> list = new ArrayList<JsonValue>();
        if (match(']')) {
            return JsonValue.ofArray(list);
        }
        while (true) {
            list.add(parseValue(depth));
            skipWhitespace();
            if (match(',')) {
                continue;
            }
            if (match(']')) {
                break;
            }
            throw error("Expected ',' or ']' in JSON array");
        }
        return JsonValue.ofArray(list);
    }

    private String parseString() {
        expectChar('"');
        StringBuilder sb = new StringBuilder();
        while (!isAtEnd()) {
            char c = advance();
            if (c == '"') {
                return sb.toString();
            }
            if (c < 0x20) {
                throw error("Unescaped control character in JSON string");
            }
            if (c == '\\') {
                if (isAtEnd()) {
                    throw error("Unterminated escape sequence in JSON string");
                }
                char esc = advance();
                switch (esc) {
                    case '"':
                        sb.append('"');
                        break;
                    case '\\':
                        sb.append('\\');
                        break;
                    case '/':
                        sb.append('/');
                        break;
                    case 'b':
                        sb.append('\b');
                        break;
                    case 'f':
                        sb.append('\f');
                        break;
                    case 'n':
                        sb.append('\n');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case 't':
                        sb.append('\t');
                        break;
                    case 'u':
                        sb.append(parseUnicodeEscape());
                        break;
                    default:
                        throw error("Invalid escape sequence '\\" + esc + "'");
                }
            } else {
                sb.append(c);
            }
        }
        throw error("Unterminated JSON string");
    }

    private char parseUnicodeEscape() {
        if (pos + 4 > input.length()) {
            throw error("Incomplete unicode escape sequence");
        }
        int code = 0;
        for (int i = 0; i < 4; i++) {
            char h = advance();
            int digit = Character.digit(h, 16);
            if (digit < 0) {
                throw error("Invalid hex digit in unicode escape: '" + h + "'");
            }
            code = (code << 4) | digit;
        }
        return (char) code;
    }

    private JsonValue parseNumber() {
        int start = pos;
        if (peek() == '-') {
            advance();
        }
        if (isAtEnd()) {
            throw error("Invalid number literal");
        }
        if (peek() == '0') {
            advance();
            if (!isAtEnd() && peek() >= '0' && peek() <= '9') {
                throw error("Leading zeros are not allowed in JSON numbers");
            }
        } else if (peek() >= '1' && peek() <= '9') {
            while (!isAtEnd() && peek() >= '0' && peek() <= '9') {
                advance();
            }
        } else {
            throw error("Invalid number literal");
        }
        if (!isAtEnd() && peek() == '.') {
            advance();
            if (isAtEnd() || peek() < '0' || peek() > '9') {
                throw error("Expected digit after decimal point");
            }
            while (!isAtEnd() && peek() >= '0' && peek() <= '9') {
                advance();
            }
        }
        if (!isAtEnd() && (peek() == 'e' || peek() == 'E')) {
            advance();
            if (!isAtEnd() && (peek() == '+' || peek() == '-')) {
                advance();
            }
            if (isAtEnd() || peek() < '0' || peek() > '9') {
                throw error("Expected exponent digits in number literal");
            }
            while (!isAtEnd() && peek() >= '0' && peek() <= '9') {
                advance();
            }
        }
        String raw = input.substring(start, pos);
        try {
            double val = Double.parseDouble(raw);
            if (Double.isNaN(val) || Double.isInfinite(val)) {
                throw error("Number out of finite double range: " + raw);
            }
            return JsonValue.ofNumber(val);
        } catch (NumberFormatException e) {
            throw error("Malformed number literal: " + raw);
        }
    }

    private void expectLiteral(String literal) {
        if (pos + literal.length() > input.length()) {
            throw error("Expected '" + literal + "'");
        }
        for (int i = 0; i < literal.length(); i++) {
            if (input.charAt(pos + i) != literal.charAt(i)) {
                throw error("Expected '" + literal + "'");
            }
        }
        for (int i = 0; i < literal.length(); i++) {
            advance();
        }
    }

    private void expectChar(char expected) {
        if (isAtEnd() || peek() != expected) {
            throw error("Expected '" + expected + "'");
        }
        advance();
    }

    private boolean match(char expected) {
        if (!isAtEnd() && peek() == expected) {
            advance();
            return true;
        }
        return false;
    }

    private void skipWhitespace() {
        while (!isAtEnd()) {
            char c = peek();
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                advance();
            } else {
                break;
            }
        }
    }

    private boolean isAtEnd() {
        return pos >= input.length();
    }

    private char peek() {
        return input.charAt(pos);
    }

    private char advance() {
        char c = input.charAt(pos++);
        if (c == '\n') {
            line++;
            column = 1;
        } else {
            column++;
        }
        return c;
    }

    private JsonParseException error(String message) {
        return new JsonParseException(message, line, column);
    }
}
