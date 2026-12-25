package dev.flayniks.nimbus;

/** You, right now: what the HUD, the daily tasks and the Crazy animations look at. */
public final class Me {
	public double x;
	public double y;
	public double z;
	public float yaw;
	/** Going up or down, in blocks per tick. */
	public double vy;
	public float health;
	public boolean alive = true;
	public int food;
	public int xp;
	public int level;
	/** How full the experience bar is, 0 to 1. */
	public float progress;
	/** The hotbar slot in hand, or -1. */
	public int slot = -1;
	/** Like "minecraft:the_nether". */
	public String dimension = "";
	public boolean peaceful;
	public boolean paused;
	/** Players in this world, you included. */
	public int players = 1;
	public boolean creative;
	public boolean spectator;
	public boolean flying;
	public boolean riding;
	public boolean gliding;
	public boolean water;
	public boolean climbing;
	public boolean ground = true;
	public boolean sprinting;
	public boolean sleeping;
	public boolean usingItem;
	/** Your fishing line is out. */
	public boolean fishing;
}
