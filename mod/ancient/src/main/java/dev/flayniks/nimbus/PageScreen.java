package dev.flayniks.nimbus;

import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Shows one of Nimbus' pages as a screen of the game's. The page paints everything; clicks, typing and the wheel go to it. */
public final class PageScreen extends GuiScreen {
	public final Page page;

	public PageScreen(Page page) {
		this.page = page;
		page.screen = this;
		page.rebuild = () -> page.layout(width, height);
	}

	@Override
	public void initGui() {
		Keyboard.enableRepeatEvents(true);
		page.layout(width, height);
	}

	@Override
	public void drawScreen(int mx, int my, float partialTick) {
		page.hold(Mouse.isButtonDown(0));
		GuiCanvas c = new GuiCanvas();
		page.paint(c, mx, my);
		c.done();
	}

	@Override
	protected void mouseClicked(int x, int y, int button) {
		if (button != 0) return;
		page.press(x, y);
		Field f = page.field;
		if (f != null) f.focus(Ui.inside(x, y, f.x, f.y, f.x + f.w, f.y + f.h));
		for (Btn b : page.buttons.toArray(new Btn[0])) {
			if (!b.active || !b.over(x, y)) continue;
			click();
			b.action.run();
			return;
		}
	}

	/** The game's own click. */
	static void click() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
		//#if MC >= 10700
		new net.minecraft.client.gui.GuiButton(0, 0, 0, "").playPressSound(mc.getSoundHandler());
		//#else
		mc.soundManager.playSoundFX("random.click", 1f, 1f);
		//#endif
	}

	@Override
	public void handleMouseInput() {
		super.handleMouseInput();
		int turned = Mouse.getEventDWheel();
		if (turned != 0) page.scrolled(turned / 120.0);
	}

	@Override
	protected void keyTyped(char letter, int key) {
		if (key == Keyboard.KEY_ESCAPE) {
			page.close();
			return;
		}
		Field f = page.field;
		if (f == null) return;
		boolean ctrl = isCtrlKeyDown();
		if (ctrl && key == Keyboard.KEY_V) f.key(-1, getClipboardString());
		else if (!f.key(Keys.glfw(key), null) && !ctrl) f.type(letter);
	}

	@Override
	public void onGuiClosed() {
		Keyboard.enableRepeatEvents(false);
		page.removed();
	}

	@Override
	public boolean doesGuiPauseGame() {
		return page.pauses();
	}
}
