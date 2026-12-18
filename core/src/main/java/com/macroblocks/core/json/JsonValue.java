package com.macroblocks.core.json;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable representation of a parsed JSON value.
 */
public final class JsonValue {
    public enum Kind {
        OBJECT,
        ARRAY,
        STRING,
        NUMBER,
        BOOLEAN,
        NULL
    }

    public static final JsonValue NULL = new JsonValue(Kind.NULL, null, null, null, 0.0, false);

    private final Kind kind;
    private final Map<String, JsonValue> objectValue;
    private final List<JsonValue> arrayValue;
    private final String stringValue;
    private final double numberValue;
    private final boolean booleanValue;

    private JsonValue(
            Kind kind,
            Map<String, JsonValue> objectValue,
            List<JsonValue> arrayValue,
            String stringValue,
            double numberValue,
            boolean booleanValue
    ) {
        this.kind = kind;
        this.objectValue = objectValue;
        this.arrayValue = arrayValue;
        this.stringValue = stringValue;
        this.numberValue = numberValue;
        this.booleanValue = booleanValue;
    }

    public static JsonValue ofObject(Map<String, JsonValue> map) {
        return new JsonValue(
                Kind.OBJECT,
                Collections.unmodifiableMap(new LinkedHashMap<String, JsonValue>(map)),
                null,
                null,
                0.0,
                false
        );
    }

    public static JsonValue ofArray(List<JsonValue> list) {
        return new JsonValue(
                Kind.ARRAY,
                null,
                Collections.unmodifiableList(list),
                null,
                0.0,
                false
        );
    }

    public static JsonValue ofString(String value) {
        return new JsonValue(Kind.STRING, null, null, value, 0.0, false);
    }

    public static JsonValue ofNumber(double value) {
        return new JsonValue(Kind.NUMBER, null, null, null, value, false);
    }

    public static JsonValue ofBoolean(boolean value) {
        return new JsonValue(Kind.BOOLEAN, null, null, null, 0.0, value);
    }

    public Kind getKind() {
        return kind;
    }

    public boolean isObject() {
        return kind == Kind.OBJECT;
    }

    public boolean isArray() {
        return kind == Kind.ARRAY;
    }

    public boolean isString() {
        return kind == Kind.STRING;
    }

    public boolean isNumber() {
        return kind == Kind.NUMBER;
    }

    public boolean isBoolean() {
        return kind == Kind.BOOLEAN;
    }

    public boolean isNull() {
        return kind == Kind.NULL;
    }

    public Map<String, JsonValue> asObject() {
        if (kind != Kind.OBJECT) {
            throw new IllegalStateException("Expected JSON OBJECT, got " + kind);
        }
        return objectValue;
    }

    public List<JsonValue> asArray() {
        if (kind != Kind.ARRAY) {
            throw new IllegalStateException("Expected JSON ARRAY, got " + kind);
        }
        return arrayValue;
    }

    public String asString() {
        if (kind != Kind.STRING) {
            throw new IllegalStateException("Expected JSON STRING, got " + kind);
        }
        return stringValue;
    }

    public double asDouble() {
        if (kind != Kind.NUMBER) {
            throw new IllegalStateException("Expected JSON NUMBER, got " + kind);
        }
        return numberValue;
    }

    public int asInt() {
        return (int) Math.round(asDouble());
    }

    public boolean asBoolean() {
        if (kind != Kind.BOOLEAN) {
            throw new IllegalStateException("Expected JSON BOOLEAN, got " + kind);
        }
        return booleanValue;
    }

    public boolean has(String key) {
        return kind == Kind.OBJECT && objectValue.containsKey(key);
    }

    public JsonValue get(String key) {
        if (kind != Kind.OBJECT) {
            return null;
        }
        return objectValue.get(key);
    }
}
