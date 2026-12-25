package dev.flayniks.nimbus;

/** A point or a direction. (Minecraft only comes with a maths library from 1.19.3 on, so Nimbus brings the little it needs.) */
public final class V3 {
	public float x;
	public float y;
	public float z;

	public V3 set(float x, float y, float z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}

	public V3 add(float dx, float dy, float dz) {
		return set(x + dx, y + dy, z + dz);
	}

	public V3 normalize() {
		float l = (float) Math.sqrt(x * x + y * y + z * z);
		return l < 1e-9f ? this : set(x / l, y / l, z / l);
	}
}
