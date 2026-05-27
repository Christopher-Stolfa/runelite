/*
 * Copyright (c) 2026, RuneLLM contributors
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package net.runelite.client.plugins.runellm;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * Cursor-style collapsible "Thinking" block. Always rendered as an agent (left-aligned) row.
 * Header has a chevron toggle, a status label and a spinner. The body shows dummy reasoning lines.
 */
class ThinkingPanel extends JPanel
{
	private static final String CHEVRON_EXPANDED = "\u25BE"; // ▾
	private static final String CHEVRON_COLLAPSED = "\u25B8"; // ▸
	private static final int ROW_GAP = 4;
	private static final float BUBBLE_WIDTH_RATIO = 0.95f;

	private static final String[] DUMMY_STEPS = {
		"Reading project files...",
		"Searching prior context...",
		"Drafting response...",
		"Reviewing answer...",
	};

	private final SpinnerIcon spinner = new SpinnerIcon(12);
	private final JLabel chevron;
	private final JLabel statusLabel;
	private final JLabel spinnerLabel;
	private final JPanel body;
	private boolean expanded = true;

	ThinkingPanel()
	{
		setLayout(new BorderLayout());
		setOpaque(false);
		setBorder(new EmptyBorder(ROW_GAP, 0, ROW_GAP, 0));
		setAlignmentX(Component.LEFT_ALIGNMENT);

		JPanel container = new JPanel(new BorderLayout());
		container.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		container.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ColorScheme.BORDER_COLOR),
			new EmptyBorder(6, 8, 6, 8)));

		JPanel header = new JPanel();
		header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
		header.setOpaque(false);
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

		chevron = new JLabel(CHEVRON_EXPANDED);
		chevron.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		chevron.setBorder(new EmptyBorder(0, 0, 0, 6));

		statusLabel = new JLabel("Thinking");
		statusLabel.setFont(FontManager.getRunescapeSmallFont().deriveFont(Font.BOLD));
		statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		spinnerLabel = new JLabel(spinner);
		spinner.setRepaintTarget(spinnerLabel);
		spinnerLabel.setBorder(new EmptyBorder(0, 6, 0, 0));
		spinnerLabel.setHorizontalAlignment(SwingConstants.LEFT);

		header.add(chevron);
		header.add(statusLabel);
		header.add(Box.createHorizontalGlue());
		header.add(spinnerLabel);

		MouseAdapter toggleListener = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				setExpanded(!expanded);
			}
		};
		header.addMouseListener(toggleListener);
		chevron.addMouseListener(toggleListener);
		statusLabel.addMouseListener(toggleListener);

		body = new JPanel();
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setOpaque(false);
		body.setBorder(new EmptyBorder(6, 4, 0, 0));

		Font stepFont = FontManager.getRunescapeSmallFont().deriveFont(Font.ITALIC);
		for (String step : DUMMY_STEPS)
		{
			JLabel stepLabel = new JLabel("\u2022  " + step);
			stepLabel.setFont(stepFont);
			stepLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			stepLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			body.add(stepLabel);
		}

		container.add(header, BorderLayout.NORTH);
		container.add(body, BorderLayout.CENTER);

		// Constrain to ~95% of panel width, anchored to the left like other agent rows.
		JPanel anchor = new JPanel(new BorderLayout())
		{
			@Override
			public Dimension getMaximumSize()
			{
				Dimension d = super.getMaximumSize();
				int parentW = getParent() != null && getParent().getWidth() > 0
					? getParent().getWidth()
					: net.runelite.client.ui.PluginPanel.PANEL_WIDTH;
				d.width = (int) (parentW * BUBBLE_WIDTH_RATIO);
				return d;
			}
		};
		anchor.setOpaque(false);
		anchor.add(container, BorderLayout.CENTER);
		add(anchor, BorderLayout.WEST);

		startAnimation();
	}

	void setExpanded(boolean expanded)
	{
		this.expanded = expanded;
		chevron.setText(expanded ? CHEVRON_EXPANDED : CHEVRON_COLLAPSED);
		body.setVisible(expanded);
		revalidate();
		repaint();
	}

	void startAnimation()
	{
		spinner.start();
	}

	void stopAnimation()
	{
		spinner.stop();
	}

	/**
	 * Mark the panel as stopped: freeze the spinner and update the header text.
	 */
	void markStopped()
	{
		stopAnimation();
		statusLabel.setText("Stopped");
	}

	/**
	 * Mark the panel as finished thinking: freeze spinner, switch header label to "Thought".
	 */
	void markFinished()
	{
		stopAnimation();
		statusLabel.setText("Thought");
	}
}
