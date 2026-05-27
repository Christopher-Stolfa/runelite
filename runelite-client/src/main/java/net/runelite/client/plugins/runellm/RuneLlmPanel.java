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
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

class RuneLlmPanel extends PluginPanel
{
	private static final int DUMMY_RESPONSE_DELAY_MS = 1800;
	private static final String SEND_TEXT = "Send";
	private static final String STOP_TEXT = "Stop";
	private static final String[] MODELS = {
		"gpt-5 (placeholder)",
		"claude-4-opus (placeholder)",
		"gemini-2-pro (placeholder)",
		"local: llama-3 (placeholder)",
	};

	private final JPanel chatHistoryPanel = new JPanel();
	private final JScrollPane chatScrollPane;
	private final JTextArea promptArea = new JTextArea(3, 20);
	private final JComboBox<String> modelCombo = new JComboBox<>(MODELS);
	private final JButton sendButton = new JButton(SEND_TEXT);
	private final JButton stopButton = new JButton(STOP_TEXT);
	private final SpinnerIcon sendSpinner = new SpinnerIcon();

	private Timer pendingResponseTimer;
	private ThinkingPanel currentThinkingPanel;

	RuneLlmPanel()
	{
		super(false);
		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(new EmptyBorder(8, 8, 8, 8));

		chatHistoryPanel.setLayout(new BoxLayout(chatHistoryPanel, BoxLayout.Y_AXIS));
		chatHistoryPanel.setBackground(ColorScheme.DARK_GRAY_COLOR);
		chatHistoryPanel.setBorder(new EmptyBorder(0, 0, 8, 0));

		// BoxLayout needs a wrapper that anchors content to the top so bubbles
		// don't get vertically centered when the chat is short.
		JPanel chatAnchor = new JPanel(new BorderLayout());
		chatAnchor.setBackground(ColorScheme.DARK_GRAY_COLOR);
		chatAnchor.add(chatHistoryPanel, BorderLayout.NORTH);

		chatScrollPane = new JScrollPane(chatAnchor);
		chatScrollPane.setBorder(BorderFactory.createEmptyBorder());
		chatScrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		chatScrollPane.getVerticalScrollBar().setUnitIncrement(16);
		chatScrollPane.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);

		add(chatScrollPane, BorderLayout.CENTER);
		add(buildInputBar(), BorderLayout.SOUTH);

		sendSpinner.setRepaintTarget(sendButton);

		appendAgentMessage("Hi! I'm RuneLLM. Pick a model below and ask me anything.");
	}

	@Override
	public Dimension getPreferredSize()
	{
		// Make the panel taller than the default so the chat area has breathing room.
		return new Dimension(PluginPanel.PANEL_WIDTH, 520);
	}

	private JPanel buildInputBar()
	{
		JPanel inputBar = new JPanel(new BorderLayout(0, 6));
		inputBar.setBackground(ColorScheme.DARK_GRAY_COLOR);
		inputBar.setBorder(new EmptyBorder(6, 0, 0, 0));

		promptArea.setLineWrap(true);
		promptArea.setWrapStyleWord(true);
		promptArea.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		promptArea.setForeground(ColorScheme.TEXT_COLOR);
		promptArea.setCaretColor(ColorScheme.TEXT_COLOR);
		promptArea.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ColorScheme.BORDER_COLOR),
			new EmptyBorder(6, 8, 6, 8)));

		// Enter -> send, Shift+Enter -> newline.
		InputMap im = promptArea.getInputMap(JComponent.WHEN_FOCUSED);
		im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "rl-send");
		im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, KeyEvent.SHIFT_DOWN_MASK), "insert-break");
		promptArea.getActionMap().put("rl-send", new AbstractAction()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				onSend();
			}
		});

		JScrollPane promptScroll = new JScrollPane(promptArea);
		promptScroll.setBorder(BorderFactory.createEmptyBorder());
		promptScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		promptScroll.getViewport().setBackground(ColorScheme.DARKER_GRAY_COLOR);

		inputBar.add(promptScroll, BorderLayout.CENTER);
		inputBar.add(buildControlsRow(), BorderLayout.SOUTH);
		return inputBar;
	}

	private JPanel buildControlsRow()
	{
		JPanel row = new JPanel(new GridBagLayout());
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(new EmptyBorder(6, 0, 0, 0));

		modelCombo.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		modelCombo.setForeground(ColorScheme.TEXT_COLOR);
		modelCombo.setFocusable(false);
		modelCombo.setSelectedIndex(0);

		stopButton.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		stopButton.setForeground(ColorScheme.TEXT_COLOR);
		stopButton.setFocusPainted(false);
		stopButton.setToolTipText("Reset the loading state and cancel the pending response.");
		stopButton.addActionListener(e -> onStop());

		sendButton.setBackground(ColorScheme.BRAND_ORANGE.darker());
		sendButton.setForeground(Color.WHITE);
		sendButton.setFocusPainted(false);
		sendButton.setIconTextGap(6);
		sendButton.addActionListener(e -> onSend());

		GridBagConstraints gbc = new GridBagConstraints();
		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.gridwidth = GridBagConstraints.REMAINDER;
		gbc.weightx = 1.0;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		gbc.insets = new Insets(0, 0, 6, 0);
		row.add(modelCombo, gbc);

		gbc.gridwidth = 1;
		gbc.fill = GridBagConstraints.NONE;
		gbc.insets = new Insets(0, 0, 0, 0);

		gbc.gridx = 0;
		gbc.gridy = 1;
		gbc.weightx = 1.0;
		gbc.anchor = GridBagConstraints.WEST;
		row.add(Box.createHorizontalGlue(), gbc);

		gbc.weightx = 0;
		gbc.anchor = GridBagConstraints.EAST;

		gbc.gridx = 1;
		gbc.insets = new Insets(0, 0, 0, 6);
		row.add(stopButton, gbc);

		gbc.gridx = 2;
		gbc.insets = new Insets(0, 0, 0, 0);
		row.add(sendButton, gbc);

		return row;
	}

	private void onSend()
	{
		if (isLoading())
		{
			// Ignore re-entrant sends while a dummy response is pending.
			return;
		}

		String text = promptArea.getText().trim();
		if (text.isEmpty())
		{
			return;
		}

		appendUserMessage(text);
		promptArea.setText("");

		setLoading(true);

		final ThinkingPanel thinking = new ThinkingPanel();
		currentThinkingPanel = thinking;
		appendRow(thinking);

		final String selectedModel = String.valueOf(modelCombo.getSelectedItem());
		pendingResponseTimer = new Timer(DUMMY_RESPONSE_DELAY_MS, e -> finishWithDummyResponse(selectedModel));
		pendingResponseTimer.setRepeats(false);
		pendingResponseTimer.start();
	}

	private void onStop()
	{
		if (pendingResponseTimer != null)
		{
			pendingResponseTimer.stop();
			pendingResponseTimer = null;
		}

		if (currentThinkingPanel != null)
		{
			currentThinkingPanel.markStopped();
			currentThinkingPanel = null;
		}

		setLoading(false);
	}

	private void finishWithDummyResponse(String selectedModel)
	{
		if (currentThinkingPanel != null)
		{
			currentThinkingPanel.markFinished();
			currentThinkingPanel.setExpanded(false);
			currentThinkingPanel = null;
		}

		String reply = "[Dummy] This is where the model response would go.\n"
			+ "Selected model: " + selectedModel;
		appendAgentMessage(reply);

		pendingResponseTimer = null;
		setLoading(false);
	}

	private boolean isLoading()
	{
		return pendingResponseTimer != null;
	}

	private void setLoading(boolean loading)
	{
		if (loading)
		{
			sendButton.setEnabled(false);
			sendButton.setText("");
			sendButton.setIcon(sendSpinner);
			sendButton.setToolTipText("Thinking...");
			sendSpinner.start();
		}
		else
		{
			sendSpinner.stop();
			sendButton.setIcon(null);
			sendButton.setText(SEND_TEXT);
			sendButton.setToolTipText(null);
			sendButton.setEnabled(true);
		}
	}

	private void appendUserMessage(String text)
	{
		appendRow(new ChatBubblePanel(ChatBubblePanel.Alignment.RIGHT, text));
	}

	private void appendAgentMessage(String text)
	{
		appendRow(new ChatBubblePanel(ChatBubblePanel.Alignment.LEFT, text));
	}

	private void appendRow(Component row)
	{
		if (row instanceof JComponent)
		{
			((JComponent) row).setAlignmentX(Component.LEFT_ALIGNMENT);
		}
		chatHistoryPanel.add(row);
		chatHistoryPanel.revalidate();
		chatHistoryPanel.repaint();
		scrollChatToBottom();
	}

	private void scrollChatToBottom()
	{
		SwingUtilities.invokeLater(() ->
		{
			JScrollBar bar = chatScrollPane.getVerticalScrollBar();
			bar.setValue(bar.getMaximum());
		});
	}
}
