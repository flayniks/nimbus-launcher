package dev.flayniks.nimbus;

/** How a player stands right now, taken from the game for whatever is drawn on or instead of them. */
public final class Avatar {
	public double x;
	public double y;
	public double z;
	/** Where they were a tick ago. */
	public double xo;
	public double yo;
	public double zo;
	public float bodyYaw;
	public float bodyYawO;
	public float headYaw;
	public float headYawO;
	public float pitch;
	public float pitchO;
	/** How far through a swing of the arm, 0 to 1. */
	public float attack;
	/** The legs' swing: how far along, and how wide. */
	public float walk;
	public float walkSpeed;
	public boolean crouch;
	public boolean swim;
	public boolean glide;
	/** Riptide. */
	public boolean spin;
	public boolean sleep;
	public boolean sit;
	public boolean climb;
	public boolean ground;
	public boolean water;
	public boolean hurt;
	/** The way the bed points, when asleep in one. */
	public boolean bed;
	public int bedX;
	public int bedZ;

	boolean lying() {
		return swim || glide || spin || sleep;
	}
}
