package com.macroblocks.core.value;

import com.macroblocks.core.bridge.Vec3d;

import java.util.Locale;

/**
 * Tagged runtime value supporting NUMBER, BOOLEAN, STRING, VECTOR3, and LIST.
 */
public final class MacroValue {
    private final ValueType type;
    private final double numberValue;
    private final boolean booleanValue;
    private final String stringValue;
    private final Vec3d vectorValue;
    private final MacroList listValue;

    private MacroValue(
            ValueType type,
            double numberValue,
            boolean booleanValue,
            String stringValue,
            Vec3d vectorValue,
            MacroList listValue
    ) {
        this.type = type;
        this.numberValue = numberValue;
        this.booleanValue = booleanValue;
        this.stringValue = stringValue;
        this.vectorValue = vectorValue;
        this.listValue = listValue;
    }

    public static MacroValue ofNumber(double value) {
        double normalized = (value == 0.0 || Double.isNaN(value) || Double.isInfinite(value)) ? 0.0 : value;
        return new MacroValue(ValueType.NUMBER, normalized, false, null, null, null);
    }

    public static MacroValue ofBoolean(boolean value) {
        return new MacroValue(ValueType.BOOLEAN, 0.0, value, null, null, null);
    }

    public static MacroValue ofString(String value) {
        return new MacroValue(ValueType.STRING, 0.0, false, value == null ? "" : value, null, null);
    }

    public static MacroValue ofVector3(Vec3d vec) {
        return new MacroValue(ValueType.VECTOR3, 0.0, false, null, vec == null ? Vec3d.ZERO : vec, null);
    }

    public static MacroValue ofVector3(double x, double y, double z) {
        return ofVector3(new Vec3d(x, y, z));
    }

    public static MacroValue ofList(MacroList list) {
        return new MacroValue(ValueType.LIST, 0.0, false, null, null, list == null ? new MacroList() : list);
    }

    public static MacroValue defaultFor(ValueType type) {
        if (type == null) {
            return ofNumber(0.0);
        }
        switch (type) {
            case NUMBER:
                return ofNumber(0.0);
            case BOOLEAN:
                return ofBoolean(false);
            case STRING:
                return ofString("");
            case VECTOR3:
                return ofVector3(Vec3d.ZERO);
            case LIST:
                return ofList(new MacroList());
            default:
                return ofNumber(0.0);
        }
    }

    public ValueType getType() {
        return type;
    }

    public double asNumber() {
        switch (type) {
            case NUMBER:
                return numberValue;
            case BOOLEAN:
                return booleanValue ? 1.0 : 0.0;
            case STRING:
                try {
                    double parsed = Double.parseDouble(stringValue.trim());
                    return (Double.isNaN(parsed) || Double.isInfinite(parsed)) ? 0.0 : parsed;
                } catch (NumberFormatException e) {
                    return 0.0;
                }
            case VECTOR3:
                return vectorValue.length();
            case LIST:
                return listValue.size();
            default:
                return 0.0;
        }
    }

    public boolean asBoolean() {
        switch (type) {
            case BOOLEAN:
                return booleanValue;
            case NUMBER:
                return numberValue != 0.0;
            case STRING:
                return !stringValue.isEmpty() && !"false".equalsIgnoreCase(stringValue.trim());
            case VECTOR3:
                return vectorValue.length() != 0.0;
            case LIST:
                return listValue.size() > 0;
            default:
                return false;
        }
    }

    public String asString() {
        switch (type) {
            case STRING:
                return stringValue;
            case NUMBER:
                if (numberValue == Math.rint(numberValue) && Math.abs(numberValue) < 1e15) {
                    return Long.toString((long) numberValue);
                }
                return String.format(Locale.ROOT, "%s", numberValue);
            case BOOLEAN:
                return Boolean.toString(booleanValue);
            case VECTOR3:
                return vectorValue.toString();
            case LIST:
                return listValue.toString();
            default:
                return "";
        }
    }

    public Vec3d asVector3() {
        switch (type) {
            case VECTOR3:
                return vectorValue;
            case NUMBER:
                return new Vec3d(numberValue, numberValue, numberValue);
            default:
                return Vec3d.ZERO;
        }
    }

    public MacroList asList() {
        if (type == ValueType.LIST) {
            return listValue;
        }
        MacroList singleton = new MacroList();
        singleton.append(this);
        return singleton;
    }

    public MacroValue deepCopy() {
        if (type == ValueType.LIST) {
            return ofList(listValue.copy());
        }
        return this;
    }

    public boolean valueEquals(MacroValue other) {
        if (other == null) {
            return false;
        }
        if (this.type != other.type) {
            if ((this.type == ValueType.NUMBER && other.type == ValueType.BOOLEAN)
                    || (this.type == ValueType.BOOLEAN && other.type == ValueType.NUMBER)) {
                return Double.compare(normalizeZero(this.asNumber()), normalizeZero(other.asNumber())) == 0;
            }
            return false;
        }
        switch (this.type) {
            case NUMBER:
                return Double.compare(normalizeZero(this.numberValue), normalizeZero(other.numberValue)) == 0;
            case BOOLEAN:
                return this.booleanValue == other.booleanValue;
            case STRING:
                return this.stringValue.equals(other.stringValue);
            case VECTOR3:
                return this.vectorValue.equals(other.vectorValue);
            case LIST:
                return this.listValue.valueEquals(other.listValue);
            default:
                return false;
        }
    }

    private static double normalizeZero(double value) {
        return value == 0.0 ? 0.0 : value;
    }

    @Override
    public String toString() {
        return asString();
    }
}
