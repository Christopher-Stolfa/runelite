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

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import javax.swing.Icon;
import javax.swing.Timer;
import net.runelite.client.ui.ColorScheme;

/**
 * A pure-Swing rotating-arc spinner painted via {@link Icon}.
 * Uses a {@link javax.swing.Timer} to bump an angle and repaint a target component while running.
 */
class SpinnerIcon implements Icon
{
	private static final int DEFAULT_SIZE = 14;
	private static final int FRAME_INTERVAL_MS = 80;
	private static final int DEGREES_PER_FRAME = 24;

	private final int size;
	private final Timer timer;
	private Component repaintTarget;
	private int angle;
	private boolean running;

	SpinnerIcon()
	{
		this(DEFAULT_SIZE);
	}

	SpinnerIcon(int size)
	{
		this.size = size;
		this.timer = new Timer(FRAME_INTERVAL_MS, e ->
		{
			angle = (angle + DEGREES_PER_FRAME) % 360;
			if (repaintTarget != null)
			{
				repaintTarget.repaint();
			}
		});
		this.timer.setRepeats(true);
	}

	void setRepaintTarget(Component component)
	{
		this.repaintTarget = component;
	}

	void start()
	{
		if (!running)
		{
			running = true;
			timer.start();
		}
	}

	void stop()
	{
		if (running)
		{
			running = false;
			timer.stop();
			if (repaintTarget != null)
			{
				repaintTarget.repaint();
			}
		}
	}

	boolean isRunning()
	{
		return running;
	}

	@Override
	public void paintIcon(Component c, Graphics g, int x, int y)
	{
		if (!running)
		{
			return;
		}

		Graphics2D g2 = (Graphics2D) g.create();
		try
		{
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			Stroke stroke = new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
			g2.setStroke(stroke);
			g2.setColor(ColorScheme.BRAND_ORANGE);
			g2.translate(x, y);
			g2.rotate(Math.toRadians(angle), size / 2.0, size / 2.0);
			g2.drawArc(1, 1, size - 2, size - 2, 0, 270);
		}
		finally
		{
			g2.dispose();
		}
	}

	@Override
	public int getIconWidth()
	{
		return size;
	}

	@Override
	public int getIconHeight()
	{
		return size;
	}
}
