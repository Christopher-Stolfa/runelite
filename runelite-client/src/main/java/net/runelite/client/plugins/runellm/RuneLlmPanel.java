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

import com.anthropic.models.messages.MessageParam;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.inject.Inject;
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
import javax.swing.border.EmptyBorder;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

class RuneLlmPanel extends PluginPanel
{
	private static final String SEND_TEXT = "Send";
	private static final String STOP_TEXT = "Stop";

	private final JPanel chatHistoryPanel = new JPanel();
	private final JScrollPane chatScrollPane;
	private final JTextArea promptArea = new JTextArea(3, 20);
	private final JComboBox<RuneLlmConfig.ClaudeModel> modelCombo =
		new JComboBox<>(RuneLlmConfig.ClaudeModel.values());
	private final JButton sendButton = new JButton(SEND_TEXT);
	private final JButton stopButton = new JButton(STOP_TEXT);
	private final SpinnerIcon sendSpinner = new SpinnerIcon();

	private final List<MessageParam> history = new ArrayList<>();

	private final ClaudeService claudeService;
	private final ConfigManager configManager;
	private final RuneLlmConfig config;

	private CompletableFuture<Void> pendingChat;
	private ThinkingPanel currentThinkingPanel;
	private boolean loading;

	@Inject
	RuneLlmPanel(ClaudeService claudeService, ConfigManager configManager, RuneLlmConfig config)
	{
		super(false);
		this.claudeService = claudeService;
		this.configManager = configManager;
		this.config = config;

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(new EmptyBorder(8, 8, 8, 8));

		chatHistoryPanel.setLayout(new BoxLayout(chatHistoryPanel, BoxLayout.Y_AXIS));
		chatHistoryPanel.setBackground(ColorScheme.DARK_GRAY_COLOR);
		chatHistoryPanel.setBorder(new EmptyBorder(0, 0, 8, 0));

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

		appendAgentMessage(welcomeMessage());
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(PluginPanel.PANEL_WIDTH, 520);
	}

	private String welcomeMessage()
	{
		if (config.apiKey() == null || config.apiKey().isEmpty())
		{
			return "Hi! I'm RuneLLM. Open the plugin settings cog and paste your Anthropic API key to get started.";
		}
		return "Hi! I'm RuneLLM. Ask me anything about Old School RuneScape.";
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
		modelCombo.setSelectedItem(config.model());
		modelCombo.addActionListener(e ->
		{
			Object sel = modelCombo.getSelectedItem();
			if (sel instanceof RuneLlmConfig.ClaudeModel && sel != config.model())
			{
				configManager.setConfiguration(RuneLlmConfig.GROUP, RuneLlmConfig.KEY_MODEL, sel);
			}
		});

		stopButton.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		stopButton.setForeground(ColorScheme.TEXT_COLOR);
		stopButton.setFocusPainted(false);
		stopButton.setToolTipText("Cancel the in-flight Claude request and reset the chat state.");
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
		if (loading)
		{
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

		final ClaudeService.Listener listener = new ClaudeService.Listener()
		{
			@Override
			public void onThinkingStep(String step)
			{
				SwingUtilities.invokeLater(() ->
				{
					if (currentThinkingPanel == thinking)
					{
						thinking.addStep(step);
						scrollChatToBottom();
					}
				});
			}

			@Override
			public void onAssistantMessage(String message)
			{
				SwingUtilities.invokeLater(() ->
				{
					if (currentThinkingPanel == thinking)
					{
						thinking.markFinished();
						thinking.setExpanded(false);
						currentThinkingPanel = null;
					}
					appendAgentMessage(message);
					setLoading(false);
				});
			}

			@Override
			public void onError(Throwable t)
			{
				SwingUtilities.invokeLater(() ->
				{
					if (currentThinkingPanel == thinking)
					{
						thinking.markStopped();
						currentThinkingPanel = null;
					}
					appendErrorMessage(t);
					setLoading(false);
				});
			}
		};

		pendingChat = claudeService.sendChat(history, text, listener);
	}

	private void onStop()
	{
		if (pendingChat != null)
		{
			pendingChat.cancel(true);
			pendingChat = null;
		}

		if (currentThinkingPanel != null)
		{
			currentThinkingPanel.markStopped();
			currentThinkingPanel = null;
		}

		setLoading(false);
	}

	private void setLoading(boolean loading)
	{
		this.loading = loading;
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
			pendingChat = null;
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

	private void appendErrorMessage(Throwable t)
	{
		String msg = t.getMessage();
		if (msg == null || msg.isEmpty())
		{
			msg = t.getClass().getSimpleName();
		}
		appendRow(new ChatBubblePanel(ChatBubblePanel.Alignment.LEFT, "Error: " + msg));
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
