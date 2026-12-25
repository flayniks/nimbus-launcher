package dev.flayniks.nimbus;

/** Moving, turning and sizing in 3D: three rows of four numbers (the fourth row is always 0 0 0 1). Each step applies before the ones already in it. */
public final class Mat4 {
	private final float[] m = new float[12];

	public Mat4() {
		identity();
	}

	public Mat4(Mat4 o) {
		System.arraycopy(o.m, 0, m, 0, 12);
	}

	/** From twelve numbers in rows, starting at `at`. */
	public Mat4(float[] rows, int at) {
		System.arraycopy(rows, at, m, 0, 12);
	}

	public Mat4 identity() {
		java.util.Arrays.fill(m, 0f);
		m[0] = m[5] = m[10] = 1f;
		return this;
	}

	public Mat4 translate(float x, float y, float z) {
		for (int r = 0; r < 12; r += 4) m[r + 3] += m[r] * x + m[r + 1] * y + m[r + 2] * z;
		return this;
	}

	public Mat4 scale(float s) {
		return scale(s, s, s);
	}

	public Mat4 scale(float x, float y, float z) {
		for (int r = 0; r < 12; r += 4) {
			m[r] *= x;
			m[r + 1] *= y;
			m[r + 2] *= z;
		}
		return this;
	}

	public Mat4 rotateX(float a) {
		return turn(1, 2, a);
	}

	public Mat4 rotateY(float a) {
		return turn(2, 0, a);
	}

	public Mat4 rotateZ(float a) {
		return turn(0, 1, a);
	}

	/** Turns from axis `i` towards axis `j`. */
	private Mat4 turn(int i, int j, float a) {
		float c = (float) Math.cos(a);
		float s = (float) Math.sin(a);
		for (int r = 0; r < 12; r += 4) {
			float p = m[r + i];
			float q = m[r + j];
			m[r + i] = p * c + q * s;
			m[r + j] = q * c - p * s;
		}
		return this;
	}

	public Mat4 mul(Mat4 o) {
		float[] b = o.m;
		for (int r = 0; r < 12; r += 4) {
			float x = m[r];
			float y = m[r + 1];
			float z = m[r + 2];
			m[r] = x * b[0] + y * b[4] + z * b[8];
			m[r + 1] = x * b[1] + y * b[5] + z * b[9];
			m[r + 2] = x * b[2] + y * b[6] + z * b[10];
			m[r + 3] += x * b[3] + y * b[7] + z * b[11];
		}
		return this;
	}

	public V3 transformPosition(V3 v) {
		return v.set(m[0] * v.x + m[1] * v.y + m[2] * v.z + m[3], m[4] * v.x + m[5] * v.y + m[6] * v.z + m[7], m[8] * v.x + m[9] * v.y + m[10] * v.z + m[11]);
	}

	public V3 transformDirection(V3 v) {
		return v.set(m[0] * v.x + m[1] * v.y + m[2] * v.z, m[4] * v.x + m[5] * v.y + m[6] * v.z, m[8] * v.x + m[9] * v.y + m[10] * v.z);
	}
}
