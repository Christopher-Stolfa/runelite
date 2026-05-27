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

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * Bridges {@link RuneLlmPanel} to the Anthropic API. Runs the Claude tool-use loop on
 * RuneLite's shared executor and emits live updates via {@link Listener}.
 */
@Slf4j
@Singleton
class ClaudeService
{
	/** Tool name exposed to Claude for full-text wiki search. */
	private static final String TOOL_SEARCH = "osrs_wiki_search";
	/** Tool name exposed to Claude for wiki page summary. */
	private static final String TOOL_SUMMARY = "osrs_wiki_summary";

	/** Cap on tool-use rounds so a misbehaving model can't loop forever. */
	private static final int MAX_ROUNDS = 8;

	interface Listener
	{
		void onThinkingStep(String text);

		void onAssistantMessage(String text);

		void onError(Throwable t);
	}

	private final RuneLlmConfig config;
	private final OsrsWikiClient wiki;
	private final ScheduledExecutorService executor;

	private volatile AnthropicClient client;
	private volatile String clientKey;

	@Inject
	ClaudeService(RuneLlmConfig config, OsrsWikiClient wiki, ScheduledExecutorService executor)
	{
		this.config = config;
		this.wiki = wiki;
		this.executor = executor;
	}

	/**
	 * Drop the cached SDK client. The next {@link #sendChat} call will build a new one with
	 * whatever the current config holds. Called on RuneLite's ConfigChanged event.
	 */
	synchronized void rebuild()
	{
		client = null;
		clientKey = null;
	}

	/**
	 * Run a tool-use chat completion on the background executor.
	 *
	 * @param history conversation history that will be appended to (assistant turns and tool results
	 *                are added in place). The caller may keep this list to maintain context across sends.
	 * @param userPrompt the latest user message; will be appended to history before the request.
	 * @param listener callback for streaming reasoning steps and the final assistant message.
	 * @return a future that completes when Claude returns a non-tool-use response or fails.
	 */
	CompletableFuture<Void> sendChat(List<MessageParam> history, String userPrompt, Listener listener)
	{
		return CompletableFuture.runAsync(() -> runLoop(history, userPrompt, listener), executor);
	}

	private void runLoop(List<MessageParam> history, String userPrompt, Listener listener)
	{
		final String apiKey = config.apiKey();
		if (apiKey == null || apiKey.isEmpty())
		{
			listener.onError(new IllegalStateException(
				"No Anthropic API key configured. Open the RuneLLM plugin settings cog and paste your sk-ant-... key."));
			return;
		}

		final AnthropicClient activeClient;
		try
		{
			activeClient = obtainClient(apiKey);
		}
		catch (Exception ex)
		{
			listener.onError(ex);
			return;
		}

		history.add(MessageParam.builder()
			.role(MessageParam.Role.USER)
			.content(userPrompt)
			.build());

		MessageCreateParams.Builder paramsBuilder = MessageCreateParams.builder()
			.model(config.model().sdkModel())
			.maxTokens((long) config.maxTokens())
			.system(config.systemPrompt())
			.messages(history);

		if (config.enableWikiTool())
		{
			paramsBuilder.addTool(buildSearchTool());
			paramsBuilder.addTool(buildSummaryTool());
		}

		MessageCreateParams params = paramsBuilder.build();

		try
		{
			for (int round = 0; round < MAX_ROUNDS; round++)
			{
				if (Thread.currentThread().isInterrupted())
				{
					log.debug("RuneLLM chat loop cancelled before round {}", round);
					return;
				}

				Message response = activeClient.messages().create(params);
				history.add(response.toParam());

				List<ToolUseBlock> toolUses = new ArrayList<>();
				StringBuilder assistantText = new StringBuilder();
				for (ContentBlock block : response.content())
				{
					block.text().ifPresent(t -> appendText(assistantText, t));
					block.toolUse().ifPresent(toolUses::add);
				}

				if (toolUses.isEmpty())
				{
					String finalText = assistantText.toString().trim();
					if (finalText.isEmpty())
					{
						finalText = "(no response)";
					}
					listener.onAssistantMessage(finalText);
					return;
				}

				List<ContentBlockParam> toolResults = new ArrayList<>();
				for (ToolUseBlock tu : toolUses)
				{
					if (Thread.currentThread().isInterrupted())
					{
						return;
					}
					Map<String, Object> input = readToolInput(tu);
					listener.onThinkingStep("Calling " + tu.name() + "(" + summariseInput(input) + ")");

					String result = invokeTool(tu.name(), input);
					listener.onThinkingStep("\u2192 " + previewResult(result));

					toolResults.add(ContentBlockParam.ofToolResult(
						ToolResultBlockParam.builder()
							.toolUseId(tu.id())
							.content(result)
							.build()));
				}

				history.add(MessageParam.builder()
					.role(MessageParam.Role.USER)
					.contentOfBlockParams(toolResults)
					.build());

				params = params.toBuilder().messages(history).build();
			}

			listener.onError(new IllegalStateException(
				"RuneLLM gave up after " + MAX_ROUNDS + " tool-use rounds without a final answer."));
		}
		catch (Exception ex)
		{
			if (Thread.currentThread().isInterrupted() || ex.getCause() instanceof InterruptedException)
			{
				log.debug("RuneLLM chat loop cancelled", ex);
				return;
			}
			listener.onError(ex);
		}
	}

	private synchronized AnthropicClient obtainClient(String apiKey)
	{
		AnthropicClient existing = this.client;
		if (existing != null && apiKey.equals(this.clientKey))
		{
			return existing;
		}
		AnthropicClient built = AnthropicOkHttpClient.builder()
			.apiKey(apiKey)
			.build();
		this.client = built;
		this.clientKey = apiKey;
		return built;
	}

	private String invokeTool(String name, Map<String, Object> input)
	{
		try
		{
			switch (name)
			{
				case TOOL_SEARCH:
				{
					String query = stringArg(input, "query");
					List<String> titles = wiki.search(query);
					if (titles.isEmpty())
					{
						return "No results.";
					}
					return String.join("\n", titles);
				}
				case TOOL_SUMMARY:
				{
					String title = stringArg(input, "title");
					return wiki.summary(title);
				}
				default:
					return "Unknown tool: " + name;
			}
		}
		catch (Exception ex)
		{
			log.warn("RuneLLM tool {} failed", name, ex);
			return "Tool error: " + ex.getMessage();
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> readToolInput(ToolUseBlock tu)
	{
		Object raw = tu._input().convert(Map.class);
		if (raw instanceof Map)
		{
			return (Map<String, Object>) raw;
		}
		return new LinkedHashMap<>();
	}

	private static String stringArg(Map<String, Object> input, String key)
	{
		Object v = input.get(key);
		return v == null ? "" : v.toString();
	}

	private static void appendText(StringBuilder sb, TextBlock text)
	{
		if (sb.length() > 0)
		{
			sb.append("\n\n");
		}
		sb.append(text.text());
	}

	private static String summariseInput(Map<String, Object> input)
	{
		if (input.isEmpty())
		{
			return "";
		}
		StringBuilder sb = new StringBuilder();
		boolean first = true;
		for (Map.Entry<String, Object> e : input.entrySet())
		{
			if (!first)
			{
				sb.append(", ");
			}
			first = false;
			sb.append(e.getKey()).append('=').append(e.getValue());
		}
		return sb.toString();
	}

	private static String previewResult(String result)
	{
		String trimmed = result.replace("\n", " ").trim();
		if (trimmed.length() > 80)
		{
			return trimmed.substring(0, 80) + "...";
		}
		return trimmed.isEmpty() ? "(empty)" : trimmed;
	}

	private static Tool buildSearchTool()
	{
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("query", Map.of(
			"type", "string",
			"description", "Free-text search query; matched against OSRS wiki article titles."));

		return Tool.builder()
			.name(TOOL_SEARCH)
			.description("Search the Old School RuneScape wiki and return up to 5 matching article titles.")
			.inputSchema(buildInputSchema(properties, List.of("query")))
			.build();
	}

	private static Tool buildSummaryTool()
	{
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("title", Map.of(
			"type", "string",
			"description", "Exact article title to fetch, e.g. \"Abyssal whip\"."));

		return Tool.builder()
			.name(TOOL_SUMMARY)
			.description("Fetch the plain-text intro of an OSRS wiki article by exact title.")
			.inputSchema(buildInputSchema(properties, List.of("title")))
			.build();
	}

	private static Tool.InputSchema buildInputSchema(Map<String, Object> properties, List<String> required)
	{
		return Tool.InputSchema.builder()
			.putAdditionalProperty("properties", JsonValue.from(properties))
			.required(required)
			.build();
	}
}
