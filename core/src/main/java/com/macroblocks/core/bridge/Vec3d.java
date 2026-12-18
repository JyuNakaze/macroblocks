package com.macroblocks.core.bridge;

import java.util.Locale;

/**
 * Immutable 3D vector used across script values and bridge coordinates.
 */
public final class Vec3d {
    public static final Vec3d ZERO = new Vec3d(0.0, 0.0, 0.0);

    public final double x;
    public final double y;
    public final double z;

    public Vec3d(double x, double y, double z) {
        this.x = normalizeZero(x);
        this.y = normalizeZero(y);
        this.z = normalizeZero(z);
    }

    private static double normalizeZero(double value) {
        return value == 0.0 ? 0.0 : value;
    }

    public Vec3d add(Vec3d other) {
        if (other == null) {
            return this;
        }
        return new Vec3d(this.x + other.x, this.y + other.y, this.z + other.z);
    }

    public Vec3d sub(Vec3d other) {
        if (other == null) {
            return this;
        }
        return new Vec3d(this.x - other.x, this.y - other.y, this.z - other.z);
    }

    public Vec3d scale(double factor) {
        return new Vec3d(this.x * factor, this.y * factor, this.z * factor);
    }

    public double dot(Vec3d other) {
        if (other == null) {
            return 0.0;
        }
        return this.x * other.x + this.y * other.y + this.z * other.z;
    }

    public Vec3d cross(Vec3d other) {
        if (other == null) {
            return ZERO;
        }
        return new Vec3d(
                this.y * other.z - this.z * other.y,
                this.z * other.x - this.x * other.z,
                this.x * other.y - this.y * other.x
        );
    }

    public double length() {
        return Math.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
    }

    public double distanceTo(Vec3d other) {
        if (other == null) {
            return length();
        }
        double dx = this.x - other.x;
        double dy = this.y - other.y;
        double dz = this.z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public Vec3d normalize() {
        double len = length();
        if (len == 0.0) {
            return ZERO;
        }
        return new Vec3d(this.x / len, this.y / len, this.z / len);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Vec3d)) {
            return false;
        }
        Vec3d other = (Vec3d) obj;
        return Double.compare(this.x, other.x) == 0
                && Double.compare(this.y, other.y) == 0
                && Double.compare(this.z, other.z) == 0;
    }

    @Override
    public int hashCode() {
        long bits = Double.doubleToLongBits(x);
        int result = (int) (bits ^ (bits >>> 32));
        bits = Double.doubleToLongBits(y);
        result = 31 * result + (int) (bits ^ (bits >>> 32));
        bits = Double.doubleToLongBits(z);
        result = 31 * result + (int) (bits ^ (bits >>> 32));
        return result;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "(%.3f, %.3f, %.3f)", x, y, z);
    }
}
