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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Minimal client for the public Old School RuneScape MediaWiki API at oldschool.runescape.wiki.
 * Calls are blocking; intended for use from a background executor (e.g. inside the Claude tool-use loop).
 */
@Slf4j
@Singleton
class OsrsWikiClient
{
	static final HttpUrl WIKI_API = HttpUrl.parse("https://oldschool.runescape.wiki/api.php");

	private static final int MAX_SEARCH_RESULTS = 5;
	private static final int MAX_SUMMARY_CHARS = 4000;

	private final OkHttpClient httpClient;
	private final RuneLlmConfig config;

	@Inject
	OsrsWikiClient(OkHttpClient httpClient, RuneLlmConfig config)
	{
		this.httpClient = httpClient;
		this.config = config;
	}

	/**
	 * MediaWiki opensearch — returns up to {@link #MAX_SEARCH_RESULTS} page titles for the query.
	 */
	List<String> search(String query) throws IOException
	{
		HttpUrl url = WIKI_API.newBuilder()
			.addQueryParameter("action", "opensearch")
			.addQueryParameter("search", query)
			.addQueryParameter("limit", Integer.toString(MAX_SEARCH_RESULTS))
			.addQueryParameter("redirects", "resolve")
			.addQueryParameter("format", "json")
			.build();

		String body = get(url);
		List<String> titles = new ArrayList<>();
		try
		{
			JsonElement root = new JsonParser().parse(body);
			if (root.isJsonArray())
			{
				JsonArray arr = root.getAsJsonArray();
				if (arr.size() >= 2 && arr.get(1).isJsonArray())
				{
					for (JsonElement el : arr.get(1).getAsJsonArray())
					{
						titles.add(el.getAsString());
					}
				}
			}
		}
		catch (Exception ex)
		{
			throw new IOException("Failed to parse opensearch response", ex);
		}
		return titles;
	}

	/**
	 * MediaWiki TextExtracts — plain-text intro of the given page title.
	 */
	String summary(String title) throws IOException
	{
		HttpUrl url = WIKI_API.newBuilder()
			.addQueryParameter("action", "query")
			.addQueryParameter("prop", "extracts")
			.addQueryParameter("exintro", "true")
			.addQueryParameter("explaintext", "true")
			.addQueryParameter("redirects", "1")
			.addQueryParameter("format", "json")
			.addQueryParameter("titles", title)
			.build();

		String body = get(url);
		try
		{
			JsonObject root = new JsonParser().parse(body).getAsJsonObject();
			JsonObject query = root.has("query") ? root.getAsJsonObject("query") : null;
			JsonObject pages = query != null && query.has("pages") ? query.getAsJsonObject("pages") : null;
			if (pages == null || pages.size() == 0)
			{
				return "No page found for title: " + title;
			}
			// pages is keyed by pageid; take the first non-missing page.
			for (String key : pages.keySet())
			{
				JsonObject page = pages.getAsJsonObject(key);
				if (page.has("extract"))
				{
					String extract = page.get("extract").getAsString();
					if (extract.isEmpty())
					{
						continue;
					}
					if (extract.length() > MAX_SUMMARY_CHARS)
					{
						extract = extract.substring(0, MAX_SUMMARY_CHARS) + "\n[truncated]";
					}
					return "Title: " + page.get("title").getAsString() + "\n\n" + extract;
				}
			}
			return "No extract available for title: " + title;
		}
		catch (Exception ex)
		{
			throw new IOException("Failed to parse extracts response", ex);
		}
	}

	private String get(HttpUrl url) throws IOException
	{
		Request request = new Request.Builder()
			.url(url)
			.header("User-Agent", config.wikiUserAgent())
			.header("Accept", "application/json")
			.build();

		try (Response response = httpClient.newCall(request).execute())
		{
			if (!response.isSuccessful())
			{
				throw new IOException("Wiki request failed: " + response.code() + " " + response.message());
			}
			ResponseBody respBody = response.body();
			if (respBody == null)
			{
				throw new IOException("Wiki request returned empty body");
			}
			return respBody.string();
		}
	}
}
