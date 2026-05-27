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

import com.anthropic.models.messages.Model;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(RuneLlmConfig.GROUP)
public interface RuneLlmConfig extends Config
{
	String GROUP = "runellm";

	String KEY_API_KEY = "anthropicApiKey";
	String KEY_MODEL = "model";

	String DEFAULT_SYSTEM_PROMPT = "You are RuneLLM, a helpful in-game assistant for Old School RuneScape "
		+ "running inside the RuneLite client. When the player asks about any in-game topic, prefer to call "
		+ "the osrs_wiki_search tool first, then osrs_wiki_summary for the most relevant title before "
		+ "answering. Keep answers concise and accurate. If the wiki has no useful info, say so plainly.";

	enum ClaudeModel
	{
		OPUS("Claude Opus 4.7", Model.CLAUDE_OPUS_4_7),
		SONNET("Claude Sonnet 4.5", Model.CLAUDE_SONNET_4_5),
		HAIKU("Claude Haiku 4.5", Model.CLAUDE_HAIKU_4_5);

		private final String label;
		private final Model sdkModel;

		ClaudeModel(String label, Model sdkModel)
		{
			this.label = label;
			this.sdkModel = sdkModel;
		}

		public Model sdkModel()
		{
			return sdkModel;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
		keyName = KEY_API_KEY,
		name = "Anthropic API key",
		description = "Your sk-ant-... key. Stored in your local RuneLite profile and never sent anywhere "
			+ "except api.anthropic.com.",
		secret = true,
		position = 1
	)
	default String apiKey()
	{
		return "";
	}

	@ConfigItem(
		keyName = KEY_MODEL,
		name = "Model",
		description = "Which Claude model RuneLLM should use for chat completions.",
		position = 2
	)
	default ClaudeModel model()
	{
		return ClaudeModel.SONNET;
	}

	@ConfigItem(
		keyName = "maxTokens",
		name = "Max response tokens",
		description = "Upper bound on tokens Claude can generate per turn.",
		position = 3
	)
	default int maxTokens()
	{
		return 2048;
	}

	@ConfigItem(
		keyName = "enableWikiTool",
		name = "Enable OSRS wiki tool",
		description = "Let Claude call the OSRS wiki (search + summary) to ground its answers.",
		position = 4
	)
	default boolean enableWikiTool()
	{
		return true;
	}

	@ConfigItem(
		keyName = "wikiUserAgent",
		name = "Wiki User-Agent",
		description = "Identifying User-Agent sent with OSRS wiki requests. The wiki's acceptable use "
			+ "policy asks for a descriptive UA so they can contact you if a query misbehaves.",
		position = 5
	)
	default String wikiUserAgent()
	{
		return "RuneLLM/0.1 RuneLite plugin";
	}

	@ConfigItem(
		keyName = "systemPrompt",
		name = "System prompt",
		description = "Top-level instructions sent on every request.",
		position = 6
	)
	default String systemPrompt()
	{
		return DEFAULT_SYSTEM_PROMPT;
	}
}
