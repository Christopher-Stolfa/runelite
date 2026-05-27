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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;

/**
 * One chat row. Lays out an inner rounded "bubble" against the left edge for agent messages
 * or the right edge for user messages, leaving a margin on the opposite side so the alignment reads.
 */
class ChatBubblePanel extends JPanel
{
	enum Alignment
	{
		LEFT,
		RIGHT
	}

	private static final int ROW_GAP = 4;
	private static final float BUBBLE_WIDTH_RATIO = 0.85f;
	private static final Insets BUBBLE_PADDING = new Insets(6, 8, 6, 8);

	ChatBubblePanel(Alignment alignment, String text)
	{
		setLayout(new BorderLayout());
		setOpaque(false);
		setBorder(new EmptyBorder(ROW_GAP, 0, ROW_GAP, 0));
		setAlignmentX(Component.LEFT_ALIGNMENT);

		Color bubbleColor = alignment == Alignment.RIGHT
			? ColorScheme.BRAND_ORANGE_TRANSPARENT
			: ColorScheme.DARKER_GRAY_COLOR;

		Bubble bubble = new Bubble(text, bubbleColor);
		add(bubble, alignment == Alignment.RIGHT ? BorderLayout.EAST : BorderLayout.WEST);
	}

	/**
	 * Rounded-rect background container for a non-editable multi-line text area.
	 */
	private static final class Bubble extends JPanel
	{
		private static final int ARC = 12;

		private final Color background;
		private final JTextArea textArea;

		Bubble(String text, Color background)
		{
			super(new BorderLayout());
			this.background = background;

			textArea = new JTextArea(text);
			textArea.setEditable(false);
			textArea.setLineWrap(true);
			textArea.setWrapStyleWord(true);
			textArea.setOpaque(false);
			textArea.setFocusable(false);
			textArea.setForeground(ColorScheme.TEXT_COLOR);
			textArea.setBorder(new EmptyBorder(BUBBLE_PADDING.top, BUBBLE_PADDING.left,
				BUBBLE_PADDING.bottom, BUBBLE_PADDING.right));

			setOpaque(false);
			add(textArea, BorderLayout.CENTER);
		}

		@Override
		public Dimension getMaximumSize()
		{
			Dimension preferred = getPreferredSize();
			int maxWidth = computeMaxBubbleWidth();
			return new Dimension(Math.min(preferred.width, maxWidth), preferred.height);
		}

		@Override
		public Dimension getPreferredSize()
		{
			int maxWidth = computeMaxBubbleWidth();
			Dimension natural = textArea.getPreferredSize();
			int padH = BUBBLE_PADDING.left + BUBBLE_PADDING.right;
			int padV = BUBBLE_PADDING.top + BUBBLE_PADDING.bottom;
			int width = Math.min(natural.width + padH, maxWidth);
			textArea.setSize(new Dimension(width - padH, Integer.MAX_VALUE));
			int height = textArea.getPreferredSize().height + padV;
			return new Dimension(width, height);
		}

		private int computeMaxBubbleWidth()
		{
			Component parent = getParent();
			int parentWidth = parent != null && parent.getWidth() > 0
				? parent.getWidth()
				: net.runelite.client.ui.PluginPanel.PANEL_WIDTH;
			return Math.max(60, (int) (parentWidth * BUBBLE_WIDTH_RATIO));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			try
			{
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(background);
				g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
			}
			finally
			{
				g2.dispose();
			}
			super.paintComponent(g);
		}
	}
}
