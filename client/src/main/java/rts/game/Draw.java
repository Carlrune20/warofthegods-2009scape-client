package rts.game;

import rt4.Fonts;
import rt4.GlRaster;
import rt4.GlRenderer;
import rt4.JagString;
import rt4.SoftwareRaster;

/** 2D drawing that works in both HD (GL) and SD mode. */
final class Draw {

	private Draw() {
	}

	static void line(int x1, int y1, int x2, int y2, int colour) {
		if (GlRenderer.enabled) {
			GlRaster.drawLine(x1, y1, x2, y2, colour);
		} else {
			SoftwareRaster.drawLine(x1, y1, x2, y2, colour);
		}
	}

	static void rect(int x, int y, int w, int h, int colour) {
		if (GlRenderer.enabled) {
			GlRaster.drawRect(x, y, w, h, colour);
		} else {
			SoftwareRaster.drawRect(x, y, w, h, colour);
		}
	}

	static void fill(int x, int y, int w, int h, int colour) {
		if (GlRenderer.enabled) {
			GlRaster.fillRect(x, y, w, h, colour);
		} else {
			SoftwareRaster.fillRect(x, y, w, h, colour);
		}
	}

	static void fillAlpha(int x, int y, int w, int h, int colour, int alpha) {
		if (GlRenderer.enabled) {
			GlRaster.fillRectAlpha(x, y, w, h, colour, alpha);
		} else {
			SoftwareRaster.fillRectAlpha(x, y, w, h, colour, alpha);
		}
	}

	static void text(String s, int x, int y, int colour) {
		if (Fonts.p12Full != null) {
			Fonts.p12Full.renderLeft(JagString.of(s), x, y, colour, 0);
		}
	}

	static void textBold(String s, int x, int y, int colour) {
		if (Fonts.b12Full != null) {
			Fonts.b12Full.renderLeft(JagString.of(s), x, y, colour, 0);
		}
	}

	static void textCentre(String s, int x, int y, int colour) {
		if (Fonts.p12Full != null) {
			Fonts.p12Full.renderCenter(JagString.of(s), x, y, colour, 0);
		}
	}

	static int width(String s) {
		return Fonts.p12Full == null ? s.length() * 6 : Fonts.p12Full.getStringWidth(JagString.of(s));
	}

	/** A health bar: green over red. */
	static void bar(int x, int y, int w, int percent, int colour) {
		fill(x, y, w, 3, 0x600000);
		fill(x, y, Math.max(0, w * percent / 100), 3, colour);
	}

	/** A button: dark panel with a border, lit when hovered. */
	static void button(Button b, boolean hovered, boolean enabled) {
		fillAlpha(b.x, b.y, b.w, b.h, hovered && enabled ? 0x4a3d2a : 0x1e1a14, 210);
		rect(b.x, b.y, b.w, b.h, hovered && enabled ? 0xffd27a : 0x8a7650);
		int colour = enabled ? 0xffffff : 0x8a8a8a;
		if (b.line2 == null) {
			textCentre(b.label, b.x + b.w / 2, b.y + b.h / 2 + 5, colour);
		} else {
			textCentre(b.label, b.x + b.w / 2, b.y + b.h / 2 - 2, colour);
			textCentre(b.line2, b.x + b.w / 2, b.y + b.h / 2 + 12, enabled ? 0xffd27a : 0x8a8a8a);
		}
	}

	/** A clickable rectangle with a label and what it does. */
	static final class Button {
		final int x, y, w, h;
		final String label;
		final String line2;
		final Runnable action;
		final boolean enabled;

		Button(int x, int y, int w, int h, String label, String line2, boolean enabled, Runnable action) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.label = label;
			this.line2 = line2;
			this.enabled = enabled;
			this.action = action;
		}

		boolean contains(int mx, int my) {
			return mx >= x && my >= y && mx < x + w && my < y + h;
		}
	}
}
