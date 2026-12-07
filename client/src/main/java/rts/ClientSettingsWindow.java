package rts;

import plugin.api.API;
import rt4.Chat;
import rt4.GameShell;
import rt4.JagString;
import rt4.MiniMenu;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Small Swing window with the RTS fork's display options (GUI scale, stretched fixed mode, render distance).
 *
 * <p>Opened from the "Client settings" right-click option on the Options tab, with Ctrl+O, or with the
 * {@code ::settings} command. Changes apply immediately and are saved when the window closes.
 */
public final class ClientSettingsWindow {

	private static final int FIXED_TOPLEVEL = 548;
	private static final int RESIZABLE_TOPLEVEL = 746;
	private static final JagString OPTIONS = JagString.parse("Options");

	private static JDialog dialog;

	private ClientSettingsWindow() {
	}

	/** Opens the window (or brings it to the front). Safe to call from any thread. */
	public static void open() {
		SwingUtilities.invokeLater(ClientSettingsWindow::openOnEdt);
	}

	/** Hotkey check, called from the client's key listener. */
	public static boolean isHotkey(KeyEvent event) {
		return event.getKeyCode() == KeyEvent.VK_O && event.isControlDown() && !event.isAltDown();
	}

	/**
	 * Handles the client-side display commands. Returns true when the command was ours, so it is not sent on
	 * to the server.
	 */
	public static boolean handleCommand(String command) {
		String[] parts = command.trim().toLowerCase().split("\\s+");
		if (parts.length == 0) {
			return false;
		}
		switch (parts[0]) {
			case "::settings":
			case "::clientsettings":
				open();
				return true;
			case "::guiscale":
				if (parts.length > 1) {
					try {
						// Accept "2", "1.5" and "200", "150%".
						double value = Double.parseDouble(parts[1].replace("%", ""));
						int percent = (int) Math.round(value <= 10 ? value * 100 : value);
						DisplaySettings.guiScalePercent = clamp(percent, 50, 400);
					} catch (NumberFormatException ignored) {
					}
				}
				DisplaySettings.requestLayout();
				DisplaySettings.save();
				message("GUI scale: " + DisplaySettings.guiScalePercent + "%");
				return true;
			case "::stretch":
			case "::stretched":
				DisplaySettings.stretchedFixed = parts.length > 1 ? parts[1].equals("on") || parts[1].equals("1") || parts[1].equals("true") : !DisplaySettings.stretchedFixed;
				DisplaySettings.requestLayout();
				DisplaySettings.save();
				message("Stretched fixed mode: " + (DisplaySettings.stretchedFixed ? "on" : "off"));
				return true;
			case "::renderdistance":
			case "::rd":
				if (parts.length > 1) {
					Integer tiles = parseInt(parts[1]);
					if (tiles != null) {
						DisplaySettings.renderDistance = clamp(tiles, DisplaySettings.MIN_RENDER_DISTANCE, DisplaySettings.MAX_RENDER_DISTANCE);
					}
				}
				DisplaySettings.requestRenderDistance();
				DisplaySettings.save();
				message("Render distance: " + DisplaySettings.renderDistance + " tiles (HD only)");
				return true;
			default:
				return false;
		}
	}

	/**
	 * Adds a "Client settings" entry to the right-click menu while the mouse is over the Options tab button.
	 * Called each frame after the menu has been built (and after plugins added their entries).
	 */
	public static void addMenuEntry() {
		for (int i = 0; i < MiniMenu.size; i++) {
			int iface = MiniMenu.intArgs2[i] >>> 16;
			if ((iface == FIXED_TOPLEVEL || iface == RESIZABLE_TOPLEVEL) && MiniMenu.ops[i] != null && OPTIONS.equalsIgnoreCase(MiniMenu.ops[i])) {
				API.InsertMiniMenuEntry("Client settings", "", ClientSettingsWindow::open);
				break;
			}
		}
	}

	private static Integer parseInt(String s) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	private static void message(String text) {
		Chat.add(null, 0, JagString.of(text));
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static void openOnEdt() {
		if (dialog != null) {
			if (dialog.isVisible()) {
				dialog.toFront();
				return;
			}
			// Rebuild so the controls show values changed by commands since the window was last open.
			dialog.dispose();
			dialog = null;
		}
		Frame owner = GameShell.fullScreenFrame != null ? GameShell.fullScreenFrame : GameShell.frame;
		dialog = new JDialog(owner, "Client settings", false);
		dialog.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
		dialog.addWindowListener(new WindowAdapter() {
			@Override
			public void windowDeactivated(WindowEvent e) {
				DisplaySettings.save();
			}

			@Override
			public void windowClosing(WindowEvent e) {
				DisplaySettings.save();
			}
		});

		JPanel panel = new JPanel(new GridBagLayout());
		panel.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = 0;
		c.anchor = GridBagConstraints.WEST;
		c.insets = new Insets(4, 4, 4, 4);
		c.fill = GridBagConstraints.HORIZONTAL;

		// GUI scale
		String[] scaleLabels = new String[DisplaySettings.GUI_SCALES.length];
		int selected = 0;
		for (int i = 0; i < scaleLabels.length; i++) {
			scaleLabels[i] = DisplaySettings.GUI_SCALES[i] + "%";
			if (DisplaySettings.GUI_SCALES[i] == DisplaySettings.guiScalePercent) {
				selected = i;
			}
		}
		JComboBox<String> scaleBox = new JComboBox<>(scaleLabels);
		scaleBox.setSelectedIndex(selected);
		scaleBox.addActionListener(e -> {
			DisplaySettings.guiScalePercent = DisplaySettings.GUI_SCALES[scaleBox.getSelectedIndex()];
			DisplaySettings.requestLayout();
		});
		panel.add(new JLabel("GUI scale"), c);
		c.gridx = 1;
		panel.add(scaleBox, c);
		c.gridx = 0;
		c.gridy++;
		c.gridwidth = 2;
		panel.add(hint("Scales the whole game (HUD and 3D view). 200% suits a 4K screen."), c);
		c.gridwidth = 1;

		// Stretched fixed mode
		c.gridy++;
		JCheckBox stretch = new JCheckBox("Stretched fixed mode", DisplaySettings.stretchedFixed);
		stretch.addActionListener(e -> {
			DisplaySettings.stretchedFixed = stretch.isSelected();
			DisplaySettings.requestLayout();
		});
		c.gridwidth = 2;
		panel.add(stretch, c);
		c.gridy++;
		panel.add(hint("In fixed mode, fills the window (keeping the aspect ratio) instead of using GUI scale."), c);
		c.gridwidth = 1;

		// Render distance
		c.gridy++;
		JLabel distanceLabel = new JLabel();
		JSlider distance = new JSlider(DisplaySettings.MIN_RENDER_DISTANCE, DisplaySettings.MAX_RENDER_DISTANCE, DisplaySettings.renderDistance);
		distance.setMajorTickSpacing(25);
		distance.setPaintTicks(true);
		Runnable updateLabel = () -> distanceLabel.setText("Render distance: " + distance.getValue() + " tiles");
		updateLabel.run();
		distance.addChangeListener(e -> {
			updateLabel.run();
			if (!distance.getValueIsAdjusting()) {
				DisplaySettings.renderDistance = distance.getValue();
				DisplaySettings.requestRenderDistance();
			}
		});
		c.gridwidth = 2;
		panel.add(distanceLabel, c);
		c.gridy++;
		panel.add(distance, c);
		c.gridy++;
		panel.add(hint("HD only. The map loads 104x104 tiles around you, so past about 52 tiles you see the edge of the loaded area."), c);

		c.gridy++;
		panel.add(hint("Open this window: right-click the Options tab, Ctrl+O, or ::settings."), c);

		JButton close = new JButton("Close");
		close.addActionListener(e -> {
			DisplaySettings.save();
			dialog.setVisible(false);
		});
		c.gridy++;
		c.fill = GridBagConstraints.NONE;
		c.anchor = GridBagConstraints.EAST;
		panel.add(close, c);

		dialog.setContentPane(panel);
		scaleFonts(panel, uiScale());
		dialog.pack();
		dialog.setResizable(false);
		dialog.setLocationRelativeTo(owner);
		dialog.setVisible(true);
	}

	/** Swing does not scale itself on a 4K screen at 100% OS scaling, so size the window by screen height. */
	private static float uiScale() {
		try {
			int height = Toolkit.getDefaultToolkit().getScreenSize().height;
			return Math.max(1.0f, Math.round(height / 1080.0f * 4.0f) / 4.0f);
		} catch (Throwable ex) {
			return 1.0f;
		}
	}

	private static void scaleFonts(Container container, float factor) {
		if (factor == 1.0f) {
			return;
		}
		for (java.awt.Component child : container.getComponents()) {
			Font font = child.getFont();
			if (font != null) {
				child.setFont(font.deriveFont(font.getSize2D() * factor));
			}
			if (child instanceof Container) {
				scaleFonts((Container) child, factor);
			}
		}
	}

	private static JLabel hint(String text) {
		JLabel label = new JLabel("<html><div style='width:" + Math.round(300 * uiScale()) + "px'>" + text + "</div></html>");
		label.setFont(label.getFont().deriveFont(Font.PLAIN, label.getFont().getSize2D() - 1f));
		label.setForeground(Color.DARK_GRAY);
		return label;
	}
}
